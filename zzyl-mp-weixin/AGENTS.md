# Zhongzhou Elder Care WeChat mini program

Follow the [workspace rules](../AGENTS.md) and [shared contributor guide](../zzyl/AGENTS.md). This directory contains the compiled WeChat project. The original uni-app Vue source is absent. Maintain the checked-in JavaScript, WXML, WXSS, and JSON directly. Keep page registration in [app.json](app.json) aligned with page paths.

## Local configuration

- Follow the [import guide](README.md). For local Spring development, run `python3 zzyl/bin/prepare-mini.py --base-url http://127.0.0.1:8081/member` from the repository root. The default without the flag targets the deployment on port 18080. The script preserves existing files, so check the selected environment before testing.
- Keep `project.config.json`, `project.private.config.json`, and `utils/env.js` local. Share settings through the [project template](project.config.example.json) and [environment template](utils/env.example.js). Keep the WeChat AppSecret on the server.
- Import this directory into WeChat DevTools. No npm install or Vue build is needed.

## Requests and verification

- Define calls in [pages/api/](pages/api/) using the [request helper](utils/request.js). The base URL already ends in `/member`. Pass relative paths such as `/roomTypes`.
- A resolved promise can contain a business failure. Check the numeric `code` before using `data`. Leave session cleanup and login redirects on 401 to the helper. Follow the [message rules](../AGENTS.md#user-facing-errors) for other failures.
- Verify affected flows in WeChat DevTools against the [member API](../zzyl/miniapp.md). Guests can view enabled room types. Login returns `data.token` and `data.nickName`. The reservation page reads the current member's cancellation count for today. State explicitly when only simulated login was tested.
