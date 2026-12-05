# Security policy

## Reporting a vulnerability

Please report vulnerabilities privately through GitHub:
**Security** tab of this repository → **Report a vulnerability**.

Do not open a public issue for security problems. You will get a response within 7 days.

## Scope

mermaid4j turns untrusted text into SVG and PNG, so the following are in scope:

- Script or markup injection in generated SVG (for example through labels, links or styles).
- Excessive CPU or memory use from crafted input (denial of service).
- Any access to the network or the file system triggered by diagram input.

## Supported versions

The project has no releases yet. After the first release, security fixes are made for the latest minor version.
