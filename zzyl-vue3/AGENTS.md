# Zhongzhou Elder Care frontend

Read the [shared project instructions](../zzyl/AGENTS.md) before working here. They include Git checks, Chinese commit message conventions, local file exclusions, and backend integration rules. Resolve paths in that guide from the sibling backend directory.

This directory is the Vue 3 project root. Run `npm ci` here for the first install or after lockfile changes. Use `npm run dev` for frontend-only development and `npm run build` to verify the production bundle. Use `../zzyl/dev.sh start` to run the whole stack. Check `../zzyl/dev.sh status` before starting another Vite process.

## Pages and requests

- Follow the [nursing project page](src/views/nursing/project/index.vue) and [API module](src/api/nursing/project.js). Reuse [useNursingCrud](src/views/nursing/useNursingCrud.js) for matching list and form behavior. Keep page-specific fields and validation in the view.
- Pass paths such as `/nursing/project/list` to the [shared client](src/utils/request.js). It supplies the environment prefix. Read `rows` and `total` for lists and `data` for details. Reset `pageNum` when applying new filters.
- Follow the [error rules](../AGENTS.md#user-facing-errors). The interceptor handles session expiry and displays request errors. Avoid duplicate notifications. Clear loading states and preserve form input after a failed save.
- Test the affected flow in the browser with synthetic data. For a list change, check filtering, pagination, and empty results. For a write, verify a rejected submission and reload the saved record. Check button visibility and server authorization when permissions change.
