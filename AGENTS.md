# Zhongzhou Elder Care workspace

Read [the project instructions](zzyl/AGENTS.md) before working on this project. They cover development, verification, commit messages, and files that must stay local.

Keep the backend `zzyl/` and Vue 3 frontend `zzyl-vue3/` as sibling directories. Run Maven and `./dev.sh` from `zzyl/` and npm commands from `zzyl-vue3/`. Preserve the workspace directory name and the Chinese site title in `zzyl-vue3/.env.development`, even though their spellings differ.

Before any Git write, confirm the repository root with `git rev-parse --show-toplevel`. If this workspace is outside a repository, continue file-based work and leave Git initialization to an explicit user request.
