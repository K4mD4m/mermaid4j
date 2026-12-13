# Security policy

## Reporting a vulnerability

Please report vulnerabilities privately through GitHub:
[Report a vulnerability](https://github.com/K4mD4m/mermaid4j/security/advisories/new)
(the **Security** tab of this repository). If you cannot use GitHub, write to
[mermaid4j@outlook.com](mailto:mermaid4j@outlook.com).

Do not open a public issue for security problems.

## Disclosure process

- You will get a response within 7 days.
- A confirmed vulnerability is fixed in a new release, published together with a GitHub security advisory.
- We aim to publish the fix within 90 days of the report and credit the reporter unless they ask otherwise.

## Scope

mermaid4j turns untrusted text into SVG and PNG, so the following are in scope:

- Script or markup injection in generated SVG (for example through labels, links or styles).
- Excessive CPU or memory use from crafted input (denial of service).
- Any access to the network or the file system triggered by diagram input.

## Supported versions

The project has no releases yet. After the first release, security fixes are made for the latest minor version.
