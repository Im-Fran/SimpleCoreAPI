# Security Policy

## Supported versions

Fixes land on `dev` and go out in the next release; older versions are not patched.

| Version | Supported |
| --- | --- |
| Latest release | ✅ |
| Anything older | ❌ |

## Reporting a vulnerability

**Please do not open a public issue for a security problem.**

Report it privately through GitHub:
[**Report a vulnerability**](https://github.com/Im-Fran/SimpleCoreAPI/security/advisories/new).

Please include:

- What the issue is, and what an attacker gets out of it.
- Steps to reproduce, or a proof of concept.
- The SimpleCoreAPI version, the platform (Paper, Spigot, BungeeCord or Velocity) with its
  version, and the Java version.

You can expect an acknowledgement within a few days and, once the report is confirmed, a fix in
the next release with credit in the advisory unless you would rather not be named. Please give a
reasonable window for a fix before disclosing publicly.

## Scope

In scope, for example: running a command without its permission, reading or writing files outside
a plugin's folder (including through zip extraction), SQL injection through `DatabaseModule`,
trusting forged plugin messages, item duplication through `MenuModule`, or a flaw in how releases
are built and signed.

Out of scope: vulnerabilities in the server, proxy or database themselves, and issues that need
a malicious plugin already installed on the server.
