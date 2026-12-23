# Zhongzhou Elder Care contributor guide

These instructions apply across the [workspace](../AGENTS.md), including the [administration site](../zzyl-vue3/AGENTS.md) and [WeChat mini program](../zzyl-mp-weixin/AGENTS.md). Paths and commands here are relative to the backend [pom.xml](pom.xml) unless stated otherwise. See the [setup guide](README.md) and [frontend guide](../zzyl-vue3/README.md) for local configuration.

## Collaboration

- Communicate in Chinese by default. Keep these instructions in English. Write concise Chinese comments when a business rule needs explanation.
- Follow the current lesson and preserve the user's exercises. Compare examples with the existing code before applying them. Bring in later course modules only when the task calls for them.
- For walkthroughs, trace one concrete action from the page through the request, controller, service, and database to the response. Explain where key values come from and how the page uses them.
- Adapt course commands to macOS. Update affected setup instructions when paths, versions, or startup behavior change.

## Git workflow

### Before changing Git state

1. Run `git rev-parse --show-toplevel` first. Confirm the result belongs to this project. If no repository exists, continue non-Git work. Do not initialize one or configure a remote without a user request.
2. Check `git status --short --branch`, `git branch --show-current`, and `git branch -vv`. Inspect existing staged and unstaged changes. Check for a detached HEAD or an unfinished merge, rebase, or cherry-pick before writing.
3. Use the branch and remote established for this project. Never assume a branch name or reuse another repository's workflow. Commit, merge, or push only within the user's authorized scope. A request to commit does not authorize a push.

### Commit conventions

- Keep each commit focused on one change. Include only the relevant source, tests, migrations, configuration, dependency lockfile updates, and necessary documentation. Separate unrelated refactoring and formatting.
- Use `type(scope): <Chinese summary>`. Keep the type and scope in English. Write the summary after the prefix and the entire explanatory body in Chinese. Preserve exact technical identifiers.
- Choose a type such as `feat`, `fix`, `refactor`, `test`, `docs`, `build`, `chore`, or `perf`. Use a short scope such as `admin`, `system`, `framework`, `ui`, `sql`, or `dev`. Suitable prefixes include `feat(system):`, `fix(ui):`, and `docs(dev):`.
- Describe the actual behavior or purpose in the subject. For nontrivial changes, explain the reason, migration or compatibility impact, and verification in the body.

### Files that must stay local

| Category | Exclude from staging and commits |
| --- | --- |
| Credentials and overrides | Backend `.env`, local `.env.local` and `.env.*.local` files, private Spring profiles, [mini program local settings](../zzyl-mp-weixin/AGENTS.md#local-configuration), credentials, tokens, cookies, private keys, keystores, and secret-bearing configuration |
| Runtime and personal data | `.local/`, uploads, logs, PID files, database dumps, backups, Redis snapshots, and real resident, family, employee, health, or identity data, including screenshots and exports |
| Build and dependency output | `target/`, `node_modules/`, `dist/`, built JARs and WARs, compiled classes, Vite caches, coverage, test reports, and browser traces |
| Local workspace files | `.idea/`, personal `.vscode/` settings, `*.iml`, `.DS_Store`, editor swap files, and temporary archives |
| Private working material | `.codex-local/`, `project-docs/`, daily summaries, personal notes, internal handovers, troubleshooting notes, private collaboration links, and downloaded course bundles |

Leave excluded files in place. Do not delete, overwrite, or archive them during commit preparation. Review tracked changes too, since ignore rules do not protect already tracked files.

Keep shared inputs eligible for review. Examples include `../zzyl-vue3/package-lock.json`, generator templates, launch scripts, [Compose](compose.yaml), Spring YAML with placeholders, and reviewed schema or migration SQL. The shared frontend files `../zzyl-vue3/.env.development`, `../zzyl-vue3/.env.staging`, and `../zzyl-vue3/.env.production` may contain public settings only. Treat every `VITE_*` value as visible to users.

### Stage, verify, and publish

- Review `git diff` and the contents of relevant untracked files. Stage explicit paths with `git add -- <path>` or selected hunks with `git add -p -- <path>`. Never use `git add .`, `git add -A`, `git commit -a`, or force-add ignored files. Preserve unrelated staged work. If the index mixes tasks, isolate the requested change without disturbing the user's staging.
- Run the relevant checks below, then inspect the complete proposed commit with these commands from the verified repository root.

```sh
git diff --cached --name-only
git diff --cached --stat
git diff --cached --check
git diff --cached
```

- Check for unrelated files, private data, and whitespace errors. If the proposed commit contains excluded material, withhold the commit and report the affected paths without reproducing secrets.
- Never use `git reset --hard`, `git clean -fd`, `git clean -fdx`, or `git stash -u` to prepare a commit. Resolve conflicts individually and preserve valid work from both sides. Never apply a blanket choice of ours or theirs.
- After committing, check `git log -1 --oneline` and `git status --short --branch`. Before an authorized push, confirm the remote and target branch, fetch the relevant remote state, and inspect divergence. Never use `--force` or `--force-with-lease` to push. If a push is rejected, inspect the remote changes before proceeding. Verify the remote branch tip after a successful push.

## Backend

- The project uses RuoYi 3.8.9, Maven `com.zzyl:zzyl`, and Spring Boot 2.5.15. Run with JDK 17 and keep source and target compatible with Java 11 and the existing `javax.*` APIs.
- Start [RuoYiApplication](zzyl-admin/src/main/java/com/zzyl/RuoYiApplication.java) in `zzyl-admin`. Set the IDEA working directory to the parent POM directory so Spring can load local settings.
- Follow [SysPostController](zzyl-admin/src/main/java/com/zzyl/web/controller/system/SysPostController.java) for validation, authorization, and responses. Put business rules in services and database access in MyBatis mappers and [XML mappings](zzyl-system/src/main/resources/mapper/system/SysPostMapper.xml). Check transactional boundaries for multi-table writes.
- Use `zzyl-system` for system management, `zzyl-framework` for security and infrastructure, `zzyl-common` for shared utilities, `zzyl-quartz` for scheduled jobs, and `zzyl-generator` for code generation. Verify the package, target module, and Vue 3 template before generating code. Preserve handwritten logic.
- Put nursing, check-in, and family member features in [zzyl-nursing-platform](zzyl-nursing-platform/). Use [zzyl-oss](zzyl-oss/) for attachment storage. Persist relative attachment references and keep provider credentials on the server.
- Follow the [nursing project controller](zzyl-nursing-platform/src/main/java/com/zzyl/nursing/controller/NursingProjectController.java) for constructor injection, `@Validated`, permissions, and API documentation. Preserve each endpoint's response type. Details use `data` in `R<T>` or `AjaxResult`. Follow existing `@Log`, `toAjax(...)`, and server-side audit field conventions for writes.
- For PageHelper lists, accept `pageNum` and `pageSize`, call `startPage()` immediately before the intended query, and return `rows` and `total` via `getDataTable(list)`. Keep existing XML queries for joins. Use only one pagination mechanism per query, including when a MyBatis-Plus mapper accepts `IPage`.
- Keep related writes in one service transaction. For [check-in](zzyl-nursing-platform/src/main/java/com/zzyl/nursing/service/impl/CheckInServiceImpl.java), recheck bed availability and fees under the existing locks. Use [NursingLookupCache](zzyl-nursing-platform/src/main/java/com/zzyl/nursing/cache/NursingLookupCache.java) for affected lookup entries so invalidation follows a successful commit.
- Use `ServiceException` for business failures with safe Chinese messages. Follow the [error rules](../AGENTS.md#user-facing-errors) when mapping exceptions in the [global handler](zzyl-framework/src/main/java/com/zzyl/framework/web/exception/GlobalExceptionHandler.java) or a specialized handler. Never forward a dependency's exception message to the client.

## Frontend and API integration

- Use Vue 3, JavaScript, Vite, Element Plus, Pinia, and npm in `../zzyl-vue3/`. Follow the [post management page](../zzyl-vue3/src/views/system/post/index.vue) and its [API module](../zzyl-vue3/src/api/system/post.js). Use `<script setup>` and reuse existing components, dictionaries, and pagination.
- Use the [shared request client](../zzyl-vue3/src/utils/request.js) with paths such as `/system/post/list`. Configuration supplies the environment prefix. Vite strips `/dev-api` before forwarding requests.
- Match `sys_menu.component` to the view path, such as `system/post/index`. Keep `sys_menu.perms`, `@PreAuthorize`, and `v-hasPermi` aligned, for example `system:post:add`. Enforce permissions on the server independently of button visibility.
- Keep `/member` requests in the [member security chain](zzyl-admin/src/main/java/com/zzyl/web/core/config/MemberSecurityConfig.java). For member-specific operations, obtain the member ID from the authenticated principal as in [FamilyMemberController](zzyl-nursing-platform/src/main/java/com/zzyl/nursing/member/FamilyMemberController.java). Keep admin and family sessions separate.

## Local services and data

- Check `./dev.sh status` before starting services. Default loopback ports are 5173 for Vite, 8081 for Spring, 13307 for MySQL, and 16380 for Redis. Check IDE and terminal processes before resolving conflicts. Leave other projects running.
- With Docker Desktop running, use `./dev.sh start` for the full stack or `./dev.sh infra` for MySQL and Redis. The script runs a packaged JAR. Use `./dev.sh restart` to rebuild and reload backend changes. Vite supports hot reload. `./dev.sh stop` also stops the project containers.
- Preserve the backend `.env` and its matching MySQL volume. Share only redacted diagnostics. The [system](sql/ry_20240629.sql) and [Quartz](sql/quartz.sql) initialization scripts contain table drops and run on an empty volume. For existing databases, provide separate incremental SQL under `sql/` with execution order and verification steps. Never replay initialization, remove volumes, or clear data without explicit authorization.

## Verification by change

| Change | Checks |
| --- | --- |
| Backend | Start with a focused JUnit test such as [NursingProjectTest](zzyl-nursing-platform/src/test/java/com/zzyl/nursing/NursingProjectTest.java). Run `mvn -pl zzyl-nursing-platform -am test` for nursing changes. Run `mvn package` or `mvn -pl zzyl-admin -am package` and verify affected endpoints. |
| Member API | Follow the [member test guide](miniapp.md). The admin module exercises simulated WeChat responses and permissions. Report live login and database checks separately. |
| Frontend | Run `npm --prefix ../zzyl-vue3 ci` for first install or lockfile changes, then `npm --prefix ../zzyl-vue3 run build`. Exercise changed pages in a browser. |
| Integration | Open the [login page](http://127.0.0.1:5173/login), check the business status of `/dev-api/captchaImage`, and test affected requests, pagination, menus, and permissions. |
| Documentation and tooling | Check links, paths, and command names. For script or Compose changes, use `bash -n dev.sh` or `docker compose config --quiet` as applicable. |

Report the changes, checks actually run, remaining gaps, and any required migration or restart. Distinguish successful builds from verified behavior. Include the commit ID and push status when applicable.
