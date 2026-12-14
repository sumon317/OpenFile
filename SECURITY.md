# Security Policy

## Supported versions

Only the **latest release** receives security fixes. Older releases are superseded by the in-app updater.

## Reporting a vulnerability

**Please do not open a public issue for security problems.**

Report them privately through GitHub Security Advisories:

1. Go to the **Security** tab of this repository.
2. Click **Report a vulnerability**.
3. Describe the issue with steps to reproduce, the affected version and the impact you expect.

You can also use this direct link: https://github.com/sumon317/OpenFile/security/advisories/new

I aim to acknowledge reports within a few days and will credit you in the advisory once it is resolved, unless you prefer to stay anonymous.

## Scope

This app handles local files, archives, saved credentials and network shares, so the following are especially interesting:

- Path traversal / Zip-Slip when extracting archives
- Bypasses of the app-private file protections for incoming intents
- Credential leakage (FTP / SFTP / SMB passwords, Keystore vault)
- FTP server sandbox escapes when serving files to a PC
- Insecure handling of externally supplied files or URLs in the auto-updater
