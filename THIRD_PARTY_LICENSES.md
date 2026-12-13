# Third-Party Licenses & Notices

This project bundles unmodified open-source ARM64 native binaries solely to provide a self-contained userspace environment on Android (`lib/arm64-v8a/`). No proprietary binaries or source code from Google LLC are included in this repository.

## Bundled Components

1. **PRoot (Termux build)**
   - Files: `lib/arm64-v8a/libproot.so`, `lib/arm64-v8a/libproot-loader.so`
   - License: GNU General Public License v2.0 or later (`GPL-2.0-or-later`)
   - Upstream source: <https://github.com/termux/proot>

2. **Samba talloc**
   - File: `lib/arm64-v8a/libtalloc.so`
   - License: GNU Lesser General Public License v3.0 or later (`LGPL-3.0-or-later`)
   - Upstream source: <https://talloc.samba.org/> / <https://github.com/termux/termux-packages>

3. **libandroid-shmem**
   - File: `lib/arm64-v8a/libandroid-shmem.so`
   - License: Apache License 2.0 (`Apache-2.0`)
   - Upstream source: <https://github.com/termux/libandroid-shmem>

## Runtime Downloads (User-Initiated)

When the user taps **Install Engine** inside the app, the device fetches the following directly from upstream servers:
- **Ubuntu Base 24.04 ARM64** (Canonical Ltd., <https://cdimage.ubuntu.com/>) — licensed under Ubuntu open-source component licenses.
- **Google Antigravity CLI (`agy`)** (<https://antigravity.google/cli/install.sh>) — fetched directly from Google by the end user and subject to Google's Terms of Service.
