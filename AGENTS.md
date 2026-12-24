# Qixun Care workspace

Read the [shared contributor guide](zzyl/AGENTS.md) before working in any module. It covers course exercises, Git, local services, data protection, and verification. Follow the more specific guide for the files you change. Communicate in Chinese, keep these guides in English, and use Chinese for user-facing text and code comments.

## Project structure

Keep the three projects as siblings. The product is **栖巡** (Qixun Care). Use `栖巡照护管理平台` for the administration site in development, staging, and production, and `栖巡家属端` for the WeChat mini program. The workspace folder can have any name. Keep display names independent of the `zzyl` module names, package names, database, and deployment settings.

| Directory | Responsibility | How to work here |
| --- | --- | --- |
| [zzyl/](zzyl/AGENTS.md) | RuoYi, Spring Boot, MyBatis, MySQL, Redis | Run Maven and `./dev.sh` from this directory. Check `./dev.sh status` before starting services. |
| [zzyl-vue3/](zzyl-vue3/AGENTS.md) | Vue 3 administration site | Run npm here. Use the existing Vite proxy and RuoYi permissions. |
| [zzyl-mp-weixin/](zzyl-mp-weixin/AGENTS.md) | WeChat mini program for families | Import this directory into WeChat DevTools. Use the member API and member login. |

## Making changes

- Trace the affected code before editing. For a page change, follow the request through the controller, service, and mapper. Preserve the user's exercises and stay within the current lesson unless the task calls for more.
- Keep the main flow easy to read. Reuse existing helpers and dependencies. Extract logic when repetition or complexity warrants it. Use short comments to explain non-obvious business decisions.
- Avoid speculative safeguards. Explain the risk and cost before proposing extra checks. Get agreement before deleting or replacing someone else's implementation.
- Validate request shape once at the backend boundary. Keep authorization, business rules, and checks against current database state on the server. A disabled button or an earlier availability check cannot reserve a bed.
- Fix repeated generation issues in the templates. Preview the result and preserve handwritten business logic. The [mini program](zzyl-mp-weixin/AGENTS.md) has its own source conventions.
- For behavior changes, start with a failing test or a reproducible UI case. Make it pass, then refactor. Exercise real rules with synthetic data and isolate external services where needed. Use the checks for the affected modules and report what was actually verified.

## User-facing errors

When writing or reviewing a message, classify the cause in the order below. Give the user a concrete next step in Chinese.

| Category | What happened | Example message |
| --- | --- | --- |
| P · Permission or configuration | A role lacks access or a required service is unconfigured | 你没有办理入住的权限，请联系管理员授权。 |
| U · Input or sequence | A field is invalid or a required step is missing | 请先上传合同文件，再提交入住申请。 |
| B · Business rule | A valid request conflicts with the current state | 该床位已被占用，请重新选择空闲床位。 |
| S · System or dependency | A service failed or the cause is unknown | 服务暂时不可用，请稍后重试。若问题持续，请联系管理员。 |

- Use P/U/B/S for internal classification. Preserve RuoYi's numeric `code`, Chinese `msg`, and the endpoint's existing `data` or `rows` and `total`. Keep login expiry and insufficient permissions distinct. Clients depend on these codes.
- A duplicate nursing plan name is a business conflict. A lost database connection is a system failure. Report uncertain cases for review and use the system message when the cause is unknown.
- Never send raw exceptions, SQL, stack traces, internal URLs, or upstream responses to users. Flag existing leaks with the file and line and get confirmation before changing unrelated behavior. Only claim an alert was sent if it actually was.
- Log only the diagnostic context needed to investigate, such as the category, operation, and an available trace ID. Exclude credentials, cookies, tokens, WeChat login codes, identity numbers, and medical report contents from logs and shared examples.

## Git and local files

Before any Git write, confirm the repository root with `git rev-parse --show-toplevel`. If this workspace is outside a repository, continue file-based work and leave Git initialization to an explicit user request.

Follow the [Git workflow](zzyl/AGENTS.md#git-workflow). Use `type(scope): 中文摘要` and write the body in Chinese. Stage only relevant files. Keep local configuration, personal notes, course assets, and real resident or family data out of commits. A commit request does not authorize a push.
