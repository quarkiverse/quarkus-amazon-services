import json
import os
import re
import subprocess
import sys
import tempfile
from pathlib import Path
from xml.etree import ElementTree

RESOURCES = Path("src/main/resources/codegen-resources")
FILES = ("service-2.json", "customization.config", "endpoint-bdd-1.json")
AWS_SDK = "https://github.com/aws/aws-sdk-java-v2.git"


def git(*args, **kwargs):
    return subprocess.run(["git", *args], check=True, text=True, stdout=subprocess.PIPE, **kwargs).stdout.strip()


def sdk_version(pom):
    version = pom.findtext("{*}properties/{*}awssdk.version", default="").strip()
    if not re.fullmatch(r"[0-9]+\.[0-9]+\.[0-9]+", version):
        raise ValueError(f"Expected an AWS SDK release version, got {version!r}")
    return version


def model_files():
    files = []
    for model in sorted(Path("services").glob(f"*/{RESOURCES}/service-2.json")):
        service = model.parts[1]
        config = model.with_name("quarkus-customization.config")
        sdk_name = json.loads(config.read_text()).get("sdkServiceName") if config.is_file() else None
        pom = ElementTree.parse(Path("services") / service / "pom.xml")
        subdirectory = pom.findtext("{*}properties/{*}remoteCodegenResourcesRelativePath", default="").strip()
        upstream = Path("services") / (sdk_name or service) / RESOURCES / subdirectory
        files.extend((upstream / name, model.with_name(name)) for name in FILES)
    if not files:
        raise ValueError("No service models found")
    return files


def sync_tree(target, version):
    files = model_files()
    with tempfile.TemporaryDirectory() as temp_dir:
        aws = Path(temp_dir) / "aws-sdk"
        git("clone", "--quiet", "--depth=1", "--filter=blob:none", "--no-checkout", "--branch", version, AWS_SDK, aws)
        patterns = "".join(f"/{upstream}\n" for upstream, _ in files)
        git("-C", aws, "sparse-checkout", "set", "--no-cone", "--stdin", input=patterns)
        git("-C", aws, "checkout", "--quiet", "--detach")

        # Build on the PR's tree while keeping the trusted main checkout and index intact.
        index_env = {**os.environ, "GIT_INDEX_FILE": str(Path(temp_dir) / "index")}
        git("read-tree", target, env=index_env)
        entries = []
        for upstream, local in files:
            source = aws / upstream
            if source.is_symlink() or not source.is_file():
                raise ValueError(f"Expected a regular AWS SDK resource at {upstream}")
            blob = git("hash-object", "-w", "--no-filters", "--", source)
            entries.append(f"100644 {blob}\t{local}\n")
        git("update-index", "--index-info", input="".join(entries), env=index_env)
        changed = git("diff", "--cached", "--name-only", "--no-renames", target, env=index_env)
        assert set(changed.splitlines()) <= {str(local) for _, local in files}, "Unexpected staged paths"
        return git("write-tree", env=index_env)


if __name__ == "__main__":
    target = sys.argv[1]
    base_version = sdk_version(ElementTree.parse("pom.xml"))
    version = sdk_version(ElementTree.fromstring(git("show", f"{target}:pom.xml")))
    if target != "HEAD" and version == base_version:
        tree = git("rev-parse", f"{target}^{{tree}}")
    else:
        tree = sync_tree(target, version)
    print(version, tree)
