FROM public.ecr.aws/amazonlinux/amazonlinux:2023-minimal@sha256:2e4204014461fc46abcd28b6d2bf6e90ede7b4bd43b83d4a43b5bf8a55abc2b2

ARG EMULATOR_VERSION
RUN set -eu; \
    verification_dir="$(mktemp -d)"; \
    cd "$verification_dir"; \
    curl -fsSL https://downloads.aws.com/keys/gpg/current.asc -o aws.asc; \
    gpg --batch --no-autostart --homedir "$verification_dir" --import aws.asc; \
    gpg --batch --homedir "$verification_dir" --export 98BCF336A3BE53B734E967C52E5BF49BD940F624 > aws.gpg; \
    test -s aws.gpg; \
    rpm_url="https://downloads.aws.com/aws-emulator/packages/aws-emulator/LTS/aws-emulator-${EMULATOR_VERSION}-1-$(uname -m).rpm"; \
    curl -fsSL "$rpm_url" -o aws-emulator.rpm; \
    curl -fsSL "$rpm_url.sig" -o aws-emulator.rpm.sig; \
    gpg --batch --homedir "$verification_dir" --no-default-keyring --keyring "$verification_dir/aws.gpg" \
        --verify aws-emulator.rpm.sig aws-emulator.rpm; \
    rpm -i aws-emulator.rpm; \
    cd /; \
    rm -rf "$verification_dir"; \
    mkdir /home/emulator; \
    chown 1000:1000 /home/emulator

USER 1000:1000
ENV HOME=/home/emulator
ENTRYPOINT ["aws-emulator"]
