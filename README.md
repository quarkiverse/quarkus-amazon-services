# Quarkus Amazon Services
<!-- ALL-CONTRIBUTORS-BADGE:START - Do not remove or modify this section -->
[![All Contributors](https://img.shields.io/badge/all_contributors-54-orange.svg?style=flat-square)](#contributors-)
<!-- ALL-CONTRIBUTORS-BADGE:END -->

[![Version](https://img.shields.io/maven-central/v/io.quarkiverse.amazonservices/quarkus-amazon-services-bom?logo=apache-maven&style=flat-square)](https://search.maven.org/artifact/io.quarkiverse.amazonservices/quarkus-amazon-services-bom)

## Introduction

This set of extensions allows you to interact with some of the AWS Services namely:

* Access Analyzer
* Account
* ACM
* Api Gateway Management Api
* AppConfig / AppConfigData
* Bedrock / Bedrock Runtime
* CloudWatch
* CloudWatch Logs
* Cognito User Pools
* Cost Explorer
* DynamoDB / DynamoDB Enhanced
* ECR
* ECS
* Elastic Load Balancing / Elastic Load Balancing v2
* EventBridge
* EventBridge Scheduler
* IAM
* Inspector / Inspector2
* IoT
* Kinesis
* KMS
* Lambda
* Marketplace Entitlements
* Marketplace Metering
* Neptune
* Payment Cryptography / Payment Cryptography Data
* RDS / RDS Data / RDS IAM Authentication Quarkus Credential Provider
* Rekognition
* Resource Groups Tagging API
* S3
* S3 Transfer Manager
* Secrets Manager
* SES / SES v2
* SFN
* SNS
* SSO
* SSO OIDC
* SQS
* SSM
* STS
* Textract
* Transfer

If a service does not yet have a service-specific extension, use the [generic AWS SDK integration](docs/modules/ROOT/pages/amazon-sdk.adoc).

Each extension provides configuration properties to configure the clients and wires everything via CDI injection. It allows to use all the HTTP client implementations available in the AWS SDK for Java 2.x :

* URL Connection HTTP client (default for synchronous call)
* Apache 5.x HTTP client
* Apache HTTP client (deprecated by the AWS SDK in favor of the Apache 5.x HTTP client)
* Netty HTTP client (default for asynchronous call)
* AWS CRT-based HTTP client (for both synchronous and asynchronous client)

This project also provide a common infrastructure based on AWS SDK code generator to make it easy to add new ones.

## Compatibility with Quarkus Core

Quarkus Amazon Services is a component of the [Quarkus Platform](https://quarkus.io/guides/platform). It is recommended to use BOMs from the Quarkus Platform.

```xml
  <properties>
    <quarkus.platform.artifact-id>quarkus-bom</quarkus.platform.artifact-id>
    <quarkus.platform.group-id>io.quarkus.platform</quarkus.platform.group-id>
    <quarkus.platform.version>3.8.0</quarkus.platform.version>
  </properties>
  <dependencyManagement>
    <dependencies>
      <dependency>
        <groupId>${quarkus.platform.group-id}</groupId>
        <artifactId>${quarkus.platform.artifact-id}</artifactId>
        <version>${quarkus.platform.version}</version>
        <type>pom</type>
        <scope>import</scope>
      </dependency>
      <dependency>
        <groupId>${quarkus.platform.group-id}</groupId>
        <artifactId>quarkus-amazon-services-bom</artifactId>
        <version>${quarkus.platform.version}</version>
        <type>pom</type>
        <scope>import</scope>
      </dependency>
    </dependencies>
  </dependencyManagement>
```

Due to differing release schedules, the Quarkus Platform may not include the latest Quarkus Amazon release. If you need specific features from the latest release, you can switch to a specific version of the Quarkus Amazon Services BOM.

```xml
  <properties>
    <quarkus.platform.artifact-id>quarkus-bom</quarkus.platform.artifact-id>
    <quarkus.platform.group-id>io.quarkus.platform</quarkus.platform.group-id>
    <quarkus.platform.version>3.8.0</quarkus.platform.version>
    <quarkus-amazon-services.version>2.12.0</quarkus-amazon-services.version>
  </properties>
  <dependencyManagement>
    <dependencies>
      <dependency>
        <groupId>${quarkus.platform.group-id}</groupId>
        <artifactId>${quarkus.platform.artifact-id}</artifactId>
        <version>${quarkus.platform.version}</version>
        <type>pom</type>
        <scope>import</scope>
      </dependency>
      <dependency>
        <groupId>io.quarkiverse.amazonservices</groupId>
        <artifactId>quarkus-amazon-services-bom</artifactId>
        <version>${quarkus-amazon-services.version}</version>
        <type>pom</type>
        <scope>import</scope>
      </dependency>
    </dependencies>
  </dependencyManagement>
```

Quarkus Amazon Services provides multiple version streams. One stream is compatible with Quarkus 2.x, while the others are designed to work with Quarkus 3.x and are aligned with Quarkus LTS.

| Quarkus      | Quarkus Amazon Services | Documentation                                                                            |
|--------------|-------------------------|------------------------------------------------------------------------------------------|
| 2.x          | 1.6.x                   | [Documentation](https://docs.quarkiverse.io/quarkus-amazon-services/1.x/index.html)      |
| 3.15.x (LTS) | 2.18.x (bug fixes only) | [Documentation](https://docs.quarkiverse.io/quarkus-amazon-services/2.18.x/index.html)   |
| [3.15, 3.20) | [2.19, 3.0) (platform)  | [Documentation](https://docs.quarkiverse.io/quarkus-amazon-services/2.x/index.html)      |
| 3.20 (LTS)   | 3.3.x (bug fixes only)  | [Documentation](https://docs.quarkiverse.io/quarkus-amazon-services/3.3.x/index.html)    |
| [3.21, 3.26) | [3.3.x, 3.9)            | [Documentation](https://docs.quarkiverse.io/quarkus-amazon-services/3.3.x/index.html)    |
| [3.26, 3.29) | [3.9.0, 3.12)           | [Documentation](https://docs.quarkiverse.io/quarkus-amazon-services/3.11.x/index.html)   |
| 3.27.x (LTS) | 3.9.x (bug fixes only)  | [Documentation](https://docs.quarkiverse.io/quarkus-amazon-services/3.9.x/index.html)    |
| [3.29, 3.33) | [3.12.0, 3.15)          | [Documentation](https://docs.quarkiverse.io/quarkus-amazon-services/3.13.x/index.html)   |
| 3.33.x (LTS) | 3.15.x (bug fixes only) | [Documentation](https://docs.quarkiverse.io/quarkus-amazon-services/3.15.x/index.html)   |
| [3.34]       | [3.16]                  | [Documentation](https://docs.quarkiverse.io/quarkus-amazon-services/3.16.x/index.html)   |
| 3.40 (LTS)   | 3.23.x (LTS)            | [Documentation](https://docs.quarkiverse.io/quarkus-amazon-services/3.23.x/index.html)   |
| [4.x, )      | [4.x, ) ()              | [Documentation](https://docs.quarkiverse.io/quarkus-amazon-services/dev/index.html)      |

Use the latest version of the corresponding stream, [the list of versions is available on Maven Central](https://search.maven.org/artifact/io.quarkiverse.amazonservices/quarkus-amazon-services-bom).

If you need fixes to be backported on the LTS branches, please open an issue.

## Contributors ✨

Thanks goes to these wonderful people ([emoji key](https://allcontributors.org/docs/en/emoji-key)):

<!-- ALL-CONTRIBUTORS-LIST:START - Do not remove or modify this section -->
<!-- prettier-ignore-start -->
<!-- markdownlint-disable -->
<table>
  <tbody>
    <tr>
      <td align="center" valign="top" width="14.28%"><a href="https://github.com/marcinczeczko"><img src="https://avatars.githubusercontent.com/u/4218395?v=4&size=100" width="100px" height="100px" alt="Marcin Czeczko"/><br /><sub><b>Marcin Czeczko</b></sub></a><br /><a href="https://github.com/quarkiverse/quarkus-amazon-services/commits?author=marcinczeczko" title="Code">💻</a> <a href="#maintenance-marcinczeczko" title="Maintenance">🚧</a></td>
      <td align="center" valign="top" width="14.28%"><a href="https://lesincroyableslivres.fr/"><img src="https://avatars.githubusercontent.com/u/1279749?v=4&size=100" width="100px" height="100px" alt="Guillaume Smet"/><br /><sub><b>Guillaume Smet</b></sub></a><br /><a href="https://github.com/quarkiverse/quarkus-amazon-services/commits?author=gsmet" title="Code">💻</a> <a href="#maintenance-gsmet" title="Maintenance">🚧</a></td>
      <td align="center" valign="top" width="14.28%"><a href="https://github.com/corentinarnaud"><img src="https://avatars.githubusercontent.com/u/15332003?v=4&size=100" width="100px" height="100px" alt="Corentin Arnaud"/><br /><sub><b>Corentin Arnaud</b></sub></a><br /><a href="https://github.com/quarkiverse/quarkus-amazon-services/commits?author=corentinarnaud" title="Code">💻</a></td>
      <td align="center" valign="top" width="14.28%"><a href="http://oscerd.github.io"><img src="https://avatars.githubusercontent.com/u/5106647?v=4&size=100" width="100px" height="100px" alt="Andrea Cosentino"/><br /><sub><b>Andrea Cosentino</b></sub></a><br /><a href="https://github.com/quarkiverse/quarkus-amazon-services/commits?author=oscerd" title="Code">💻</a></td>
      <td align="center" valign="top" width="14.28%"><a href="https://github.com/emattheis"><img src="https://avatars.githubusercontent.com/u/18270192?v=4&size=100" width="100px" height="100px" alt="Erik Mattheis"/><br /><sub><b>Erik Mattheis</b></sub></a><br /><a href="https://github.com/quarkiverse/quarkus-amazon-services/commits?author=emattheis" title="Code">💻</a></td>
      <td align="center" valign="top" width="14.28%"><a href="https://github.com/famod"><img src="https://avatars.githubusercontent.com/u/22860528?v=4&size=100" width="100px" height="100px" alt="Falko Modler"/><br /><sub><b>Falko Modler</b></sub></a><br /><a href="https://github.com/quarkiverse/quarkus-amazon-services/commits?author=famod" title="Code">💻</a></td>
      <td align="center" valign="top" width="14.28%"><a href="https://github.com/stuartwdouglas"><img src="https://avatars.githubusercontent.com/u/328571?v=4&size=100" width="100px" height="100px" alt="Stuart Douglas"/><br /><sub><b>Stuart Douglas</b></sub></a><br /><a href="https://github.com/quarkiverse/quarkus-amazon-services/commits?author=stuartwdouglas" title="Code">💻</a></td>
    </tr>
    <tr>
      <td align="center" valign="top" width="14.28%"><a href="https://github.com/kdubb"><img src="https://avatars.githubusercontent.com/u/787655?v=4&size=100" width="100px" height="100px" alt="Kevin Wooten"/><br /><sub><b>Kevin Wooten</b></sub></a><br /><a href="https://github.com/quarkiverse/quarkus-amazon-services/commits?author=kdubb" title="Code">💻</a></td>
      <td align="center" valign="top" width="14.28%"><a href="https://resume.fedorenko-d.ru/"><img src="https://avatars.githubusercontent.com/u/587257?v=4&size=100" width="100px" height="100px" alt="Fedorenko Dmitrij"/><br /><sub><b>Fedorenko Dmitrij</b></sub></a><br /><a href="https://github.com/quarkiverse/quarkus-amazon-services/commits?author=c0va23" title="Code">💻</a></td>
      <td align="center" valign="top" width="14.28%"><a href="https://www.inulogic.fr"><img src="https://avatars.githubusercontent.com/u/88554524?v=4&size=100" width="100px" height="100px" alt="Sébastien CROCQUESEL"/><br /><sub><b>Sébastien CROCQUESEL</b></sub></a><br /><a href="https://github.com/quarkiverse/quarkus-amazon-services/commits?author=scrocquesel" title="Code">💻</a> <a href="#maintenance-scrocquesel" title="Maintenance">🚧</a></td>
      <td align="center" valign="top" width="14.28%"><a href="https://github.com/hamburml"><img src="https://avatars.githubusercontent.com/u/7239350?v=4&size=100" width="100px" height="100px" alt="Michael Hamburger"/><br /><sub><b>Michael Hamburger</b></sub></a><br /><a href="https://github.com/quarkiverse/quarkus-amazon-services/commits?author=hamburml" title="Code">💻</a></td>
      <td align="center" valign="top" width="14.28%"><a href="https://www.nithanim.me/"><img src="https://avatars.githubusercontent.com/u/2402064?v=4&size=100" width="100px" height="100px" alt="Nithanim"/><br /><sub><b>Nithanim</b></sub></a><br /><a href="https://github.com/quarkiverse/quarkus-amazon-services/commits?author=Nithanim" title="Code">💻</a></td>
      <td align="center" valign="top" width="14.28%"><a href="https://github.com/Temdegon"><img src="https://avatars.githubusercontent.com/u/708289?v=4&size=100" width="100px" height="100px" alt="Pavel"/><br /><sub><b>Pavel</b></sub></a><br /><a href="https://github.com/quarkiverse/quarkus-amazon-services/commits?author=Temdegon" title="Code">💻</a></td>
      <td align="center" valign="top" width="14.28%"><a href="https://github.com/dagrammy"><img src="https://avatars.githubusercontent.com/u/14089875?v=4&size=100" width="100px" height="100px" alt="dagrammy"/><br /><sub><b>dagrammy</b></sub></a><br /><a href="https://github.com/quarkiverse/quarkus-amazon-services/commits?author=dagrammy" title="Code">💻</a></td>
    </tr>
    <tr>
      <td align="center" valign="top" width="14.28%"><a href="https://github.com/ranjanashish"><img src="https://avatars.githubusercontent.com/u/113700?v=4&size=100" width="100px" height="100px" alt="Ashish Ranjan"/><br /><sub><b>Ashish Ranjan</b></sub></a><br /><a href="https://github.com/quarkiverse/quarkus-amazon-services/commits?author=ranjanashish" title="Code">💻</a></td>
      <td align="center" valign="top" width="14.28%"><a href="https://github.com/thiko"><img src="https://avatars.githubusercontent.com/u/4712764?v=4&size=100" width="100px" height="100px" alt="thiko"/><br /><sub><b>thiko</b></sub></a><br /><a href="https://github.com/quarkiverse/quarkus-amazon-services/commits?author=thiko" title="Code">💻</a></td>
      <td align="center" valign="top" width="14.28%"><a href="http://surunairdejava.com"><img src="https://avatars.githubusercontent.com/u/1970634?v=4&size=100" width="100px" height="100px" alt="Cedric Thiebault"/><br /><sub><b>Cedric Thiebault</b></sub></a><br /><a href="https://github.com/quarkiverse/quarkus-amazon-services/commits?author=cthiebault" title="Code">💻</a></td>
      <td align="center" valign="top" width="14.28%"><a href="https://github.com/krisgerhard"><img src="https://avatars.githubusercontent.com/u/11822359?v=4&size=100" width="100px" height="100px" alt="Kris-Gerhard"/><br /><sub><b>Kris-Gerhard</b></sub></a><br /><a href="https://github.com/quarkiverse/quarkus-amazon-services/commits?author=krisgerhard" title="Code">💻</a></td>
      <td align="center" valign="top" width="14.28%"><a href="https://github.com/Nonoelgringo"><img src="https://avatars.githubusercontent.com/u/9656394?v=4&size=100" width="100px" height="100px" alt="Arnaud Bailly"/><br /><sub><b>Arnaud Bailly</b></sub></a><br /><a href="https://github.com/quarkiverse/quarkus-amazon-services/commits?author=Nonoelgringo" title="Code">💻</a></td>
      <td align="center" valign="top" width="14.28%"><a href="https://thejavaguy.org/"><img src="https://avatars.githubusercontent.com/u/11942401?v=4&size=100" width="100px" height="100px" alt="Ivan Milosavljević"/><br /><sub><b>Ivan Milosavljević</b></sub></a><br /><a href="https://github.com/quarkiverse/quarkus-amazon-services/commits?author=TheJavaGuy" title="Documentation">📖</a></td>
      <td align="center" valign="top" width="14.28%"><a href="https://github.com/tpenakov"><img src="https://avatars.githubusercontent.com/u/8676603?v=4&size=100" width="100px" height="100px" alt="Triphon Penakov"/><br /><sub><b>Triphon Penakov</b></sub></a><br /><a href="https://github.com/quarkiverse/quarkus-amazon-services/commits?author=tpenakov" title="Code">💻</a></td>
    </tr>
    <tr>
      <td align="center" valign="top" width="14.28%"><a href="https://www.ryandens.com"><img src="https://avatars.githubusercontent.com/u/8192732?v=4&size=100" width="100px" height="100px" alt="Ryan Dens"/><br /><sub><b>Ryan Dens</b></sub></a><br /><a href="#ideas-ryandens" title="Ideas, Planning, & Feedback">🤔</a></td>
      <td align="center" valign="top" width="14.28%"><a href="https://github.com/bwhove"><img src="https://avatars.githubusercontent.com/u/10963247?v=4&size=100" width="100px" height="100px" alt="Bas Hovestad"/><br /><sub><b>Bas Hovestad</b></sub></a><br /><a href="https://github.com/quarkiverse/quarkus-amazon-services/commits?author=bwhove" title="Code">💻</a></td>
      <td align="center" valign="top" width="14.28%"><a href="https://github.com/andrezimmermann"><img src="https://avatars.githubusercontent.com/u/2397101?v=4&size=100" width="100px" height="100px" alt="André Zimmermann"/><br /><sub><b>André Zimmermann</b></sub></a><br /><a href="https://github.com/quarkiverse/quarkus-amazon-services/commits?author=andrezimmermann" title="Code">💻</a></td>
      <td align="center" valign="top" width="14.28%"><a href="https://github.com/LoiueFragosoUwUr"><img src="https://avatars.githubusercontent.com/u/126754704?v=4&size=100" width="100px" height="100px" alt="Louie壮真UwUr_柔"/><br /><sub><b>Louie壮真UwUr_柔</b></sub></a><br /><a href="https://github.com/quarkiverse/quarkus-amazon-services/commits?author=LoiueFragosoUwUr" title="Documentation">📖</a></td>
      <td align="center" valign="top" width="14.28%"><a href="https://github.com/javaduke"><img src="https://avatars.githubusercontent.com/u/561559?v=4&size=100" width="100px" height="100px" alt="javaduke"/><br /><sub><b>javaduke</b></sub></a><br /><a href="https://github.com/quarkiverse/quarkus-amazon-services/commits?author=javaduke" title="Code">💻</a></td>
      <td align="center" valign="top" width="14.28%"><a href="https://github.com/holomekc"><img src="https://avatars.githubusercontent.com/u/30546982?v=4&size=100" width="100px" height="100px" alt="holomekc"/><br /><sub><b>holomekc</b></sub></a><br /><a href="https://github.com/quarkiverse/quarkus-amazon-services/commits?author=holomekc" title="Code">💻</a></td>
      <td align="center" valign="top" width="14.28%"><a href="https://github.com/brunoguic"><img src="https://avatars.githubusercontent.com/u/719039?v=4&size=100" width="100px" height="100px" alt="Bruno Castro"/><br /><sub><b>Bruno Castro</b></sub></a><br /><a href="https://github.com/quarkiverse/quarkus-amazon-services/commits?author=brunoguic" title="Code">💻</a></td>
    </tr>
    <tr>
      <td align="center" valign="top" width="14.28%"><a href="https://github.com/ketola"><img src="https://avatars.githubusercontent.com/u/966606?v=4&size=100" width="100px" height="100px" alt="Sauli Ketola"/><br /><sub><b>Sauli Ketola</b></sub></a><br /><a href="https://github.com/quarkiverse/quarkus-amazon-services/commits?author=ketola" title="Code">💻</a></td>
      <td align="center" valign="top" width="14.28%"><a href="https://github.com/ozangunalp"><img src="https://avatars.githubusercontent.com/u/294765?v=4&size=100" width="100px" height="100px" alt="Ozan Gunalp"/><br /><sub><b>Ozan Gunalp</b></sub></a><br /><a href="https://github.com/quarkiverse/quarkus-amazon-services/commits?author=ozangunalp" title="Code">💻</a></td>
      <td align="center" valign="top" width="14.28%"><a href="https://github.com/adampoplawski"><img src="https://avatars.githubusercontent.com/u/24206314?v=4&size=100" width="100px" height="100px" alt="adampoplawski"/><br /><sub><b>adampoplawski</b></sub></a><br /><a href="https://github.com/quarkiverse/quarkus-amazon-services/commits?author=adampoplawski" title="Code">💻</a></td>
      <td align="center" valign="top" width="14.28%"><a href="https://github.com/ruicardoso-bx"><img src="https://avatars.githubusercontent.com/u/183093049?v=4&size=100" width="100px" height="100px" alt="ruicardoso-bx"/><br /><sub><b>ruicardoso-bx</b></sub></a><br /><a href="https://github.com/quarkiverse/quarkus-amazon-services/commits?author=ruicardoso-bx" title="Code">💻</a></td>
      <td align="center" valign="top" width="14.28%"><a href="https://johnathangilday.com"><img src="https://avatars.githubusercontent.com/u/1431609?v=4&size=100" width="100px" height="100px" alt="Johnathan Gilday"/><br /><sub><b>Johnathan Gilday</b></sub></a><br /><a href="https://github.com/quarkiverse/quarkus-amazon-services/commits?author=gilday" title="Code">💻</a></td>
      <td align="center" valign="top" width="14.28%"><a href="https://github.com/pcasaes"><img src="https://avatars.githubusercontent.com/u/1569429?v=4&size=100" width="100px" height="100px" alt="Paulo Casaes"/><br /><sub><b>Paulo Casaes</b></sub></a><br /><a href="https://github.com/quarkiverse/quarkus-amazon-services/commits?author=pcasaes" title="Code">💻</a></td>
      <td align="center" valign="top" width="14.28%"><a href="https://github.com/Fabccc"><img src="https://avatars.githubusercontent.com/u/33267330?v=4&size=100" width="100px" height="100px" alt="Fabien C."/><br /><sub><b>Fabien C.</b></sub></a><br /><a href="https://github.com/quarkiverse/quarkus-amazon-services/commits?author=Fabccc" title="Code">💻</a></td>
    </tr>
    <tr>
      <td align="center" valign="top" width="14.28%"><a href="https://github.com/raphael5178"><img src="https://avatars.githubusercontent.com/u/85692804?v=4&size=100" width="100px" height="100px" alt="Raphael Santos"/><br /><sub><b>Raphael Santos</b></sub></a><br /><a href="https://github.com/quarkiverse/quarkus-amazon-services/commits?author=raphael5178" title="Code">💻</a></td>
      <td align="center" valign="top" width="14.28%"><a href="https://github.com/mzellho"><img src="https://avatars.githubusercontent.com/u/5822722?v=4&size=100" width="100px" height="100px" alt="Maximilian Zellhofer"/><br /><sub><b>Maximilian Zellhofer</b></sub></a><br /><a href="https://github.com/quarkiverse/quarkus-amazon-services/commits?author=mzellho" title="Code">💻</a> <a href="https://github.com/quarkiverse/quarkus-amazon-services/commits?author=mzellho" title="Documentation">📖</a></td>
      <td align="center" valign="top" width="14.28%"><a href="https://github.com/majchrzw"><img src="https://avatars.githubusercontent.com/u/95643176?v=4&size=100" width="100px" height="100px" alt="Wojciech Majchrzak"/><br /><sub><b>Wojciech Majchrzak</b></sub></a><br /><a href="https://github.com/quarkiverse/quarkus-amazon-services/commits?author=majchrzw" title="Code">💻</a></td>
      <td align="center" valign="top" width="14.28%"><a href="https://github.com/jcarranzan"><img src="https://avatars.githubusercontent.com/u/75727563?v=4&size=100" width="100px" height="100px" alt="Jose Carranza"/><br /><sub><b>Jose Carranza</b></sub></a><br /><a href="https://github.com/quarkiverse/quarkus-amazon-services/commits?author=jcarranzan" title="Code">💻</a></td>
      <td align="center" valign="top" width="14.28%"><a href="https://foivos.zakkak.net"><img src="https://avatars.githubusercontent.com/u/1435395?v=4&size=100" width="100px" height="100px" alt="Foivos Zakkak"/><br /><sub><b>Foivos Zakkak</b></sub></a><br /><a href="https://github.com/quarkiverse/quarkus-amazon-services/commits?author=zakkak" title="Code">💻</a></td>
      <td align="center" valign="top" width="14.28%"><a href="https://melloware.com"><img src="https://avatars.githubusercontent.com/u/4399574?v=4&size=100" width="100px" height="100px" alt="Melloware"/><br /><sub><b>Melloware</b></sub></a><br /><a href="https://github.com/quarkiverse/quarkus-amazon-services/commits?author=melloware" title="Code">💻</a></td>
      <td align="center" valign="top" width="14.28%"><a href="https://github.com/brucej72gg"><img src="https://avatars.githubusercontent.com/u/230523548?v=4&size=100" width="100px" height="100px" alt="brucej72gg"/><br /><sub><b>brucej72gg</b></sub></a><br /><a href="#ideas-brucej72gg" title="Ideas, Planning, & Feedback">🤔</a> <a href="#example-brucej72gg" title="Examples">💡</a></td>
    </tr>
    <tr>
      <td align="center" valign="top" width="14.28%"><a href="https://www.hamoni.ai"><img src="https://avatars.githubusercontent.com/u/189804614?v=4&size=100" width="100px" height="100px" alt="Tim Hurman"/><br /><sub><b>Tim Hurman</b></sub></a><br /><a href="https://github.com/quarkiverse/quarkus-amazon-services/commits?author=timhamoni" title="Code">💻</a></td>
      <td align="center" valign="top" width="14.28%"><a href="https://github.com/jgrumboe"><img src="https://avatars.githubusercontent.com/u/5127047?v=4&size=100" width="100px" height="100px" alt="Johannes Grumböck"/><br /><sub><b>Johannes Grumböck</b></sub></a><br /><a href="https://github.com/quarkiverse/quarkus-amazon-services/commits?author=jgrumboe" title="Code">💻</a></td>
      <td align="center" valign="top" width="14.28%"><a href="https://www.linkedin.com/in/anis-ikram-1ab910146/"><img src="https://avatars.githubusercontent.com/u/98950164?v=4&size=100" width="100px" height="100px" alt="Anis Ikram"/><br /><sub><b>Anis Ikram</b></sub></a><br /><a href="https://github.com/quarkiverse/quarkus-amazon-services/commits?author=anisikram" title="Documentation">📖</a></td>
      <td align="center" valign="top" width="14.28%"><a href="https://www.hamoni.ai"><img src="https://avatars.githubusercontent.com/u/14856878?v=4&size=100" width="100px" height="100px" alt="kanwhoa"/><br /><sub><b>kanwhoa</b></sub></a><br /><a href="https://github.com/quarkiverse/quarkus-amazon-services/commits?author=kanwhoa" title="Code">💻</a></td>
      <td align="center" valign="top" width="14.28%"><a href="https://github.com/sgdesmet"><img src="https://avatars.githubusercontent.com/u/1021366?v=4&size=100" width="100px" height="100px" alt="Stein Desmet"/><br /><sub><b>Stein Desmet</b></sub></a><br /><a href="https://github.com/quarkiverse/quarkus-amazon-services/commits?author=sgdesmet" title="Code">💻</a></td>
      <td align="center" valign="top" width="14.28%"><a href="https://github.com/luneo7"><img src="https://avatars.githubusercontent.com/u/8834774?v=4&size=100" width="100px" height="100px" alt="Lucas Rogerio Caetano Ferreira"/><br /><sub><b>Lucas Rogerio Caetano Ferreira</b></sub></a><br /><a href="https://github.com/quarkiverse/quarkus-amazon-services/commits?author=luneo7" title="Code">💻</a></td>
      <td align="center" valign="top" width="14.28%"><a href="https://github.com/dgswan"><img src="https://avatars.githubusercontent.com/u/2815502?v=4&size=100" width="100px" height="100px" alt="Dmitry Lebedko"/><br /><sub><b>Dmitry Lebedko</b></sub></a><br /><a href="https://github.com/quarkiverse/quarkus-amazon-services/commits?author=dgswan" title="Code">💻</a></td>
    </tr>
    <tr>
      <td align="center" valign="top" width="14.28%"><a href="https://github.com/danielmaison"><img src="https://avatars.githubusercontent.com/u/724769?v=4&size=100" width="100px" height="100px" alt="Daniel Maison"/><br /><sub><b>Daniel Maison</b></sub></a><br /><a href="https://github.com/quarkiverse/quarkus-amazon-services/commits?author=danielmaison" title="Code">💻</a></td>
      <td align="center" valign="top" width="14.28%"><a href="https://github.com/MBBekier"><img src="https://avatars.githubusercontent.com/u/221687905?v=4&size=100" width="100px" height="100px" alt="MBBekier"/><br /><sub><b>MBBekier</b></sub></a><br /><a href="https://github.com/quarkiverse/quarkus-amazon-services/commits?author=MBBekier" title="Code">💻</a></td>
      <td align="center" valign="top" width="14.28%"><a href="https://github.com/matheusandre1"><img src="https://avatars.githubusercontent.com/u/92062874?v=4&size=100" width="100px" height="100px" alt="Matheus André"/><br /><sub><b>Matheus André</b></sub></a><br /><a href="https://github.com/quarkiverse/quarkus-amazon-services/commits?author=matheusandre1" title="Code">💻</a></td>
      <td align="center" valign="top" width="14.28%"><a href="https://amaechler.com"><img src="https://avatars.githubusercontent.com/u/1240238?v=4&size=100" width="100px" height="100px" alt="Andreas Maechler"/><br /><sub><b>Andreas Maechler</b></sub></a><br /><a href="https://github.com/quarkiverse/quarkus-amazon-services/issues?q=author%3Aamaechler" title="Bug reports">🐛</a> <a href="https://github.com/quarkiverse/quarkus-amazon-services/commits?author=amaechler" title="Code">💻</a></td>
      <td align="center" valign="top" width="14.28%"><a href="https://github.com/synop-erik"><img src="https://avatars.githubusercontent.com/u/223183726?v=4&size=100" width="100px" height="100px" alt="Erik Mattheis"/><br /><sub><b>Erik Mattheis</b></sub></a><br /><a href="https://github.com/quarkiverse/quarkus-amazon-services/commits?author=synop-erik" title="Code">💻</a></td>
    </tr>
  </tbody>
</table>

<!-- markdownlint-restore -->
<!-- prettier-ignore-end -->

<!-- ALL-CONTRIBUTORS-LIST:END -->

This project follows the [all-contributors](https://github.com/all-contributors/all-contributors) specification. Contributions of any kind welcome!
