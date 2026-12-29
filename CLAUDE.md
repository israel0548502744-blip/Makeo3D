# Sculpzy

Android app (Galaxy S25 Ultra, SM8750): photo → 3D model, fully on-device (ONNX Runtime + QNN NPU). TripoSG is the main model, TripoSR the fast one.
Package id is still `com.triposr.mobile`.

## Rules
- **Before any upload to Google Play (user rule, 2026-12-25): replace the signing key with a new one kept only in GitHub secrets, and make this repo private. Do not upload before both are done.**
- Start by reading `docs/HANDOFF.md` (current state, plan, lessons); update it after each milestone.
- The user asked for continuous work (25.12.2026): take the next open item in `docs/WORKPLAN.md`.
- Every build has an `apk-N` git tag (restore points); list milestone builds in HANDOFF section 7.
- Answer the user in Hebrew.
- Only commercially permissive licenses (MIT/Apache/BSD/OFL). No non-commercial code or weights.
- Never claim something works without a real test (CI run, screenshot, or the user's device report).
- Work on branch `ccr-755aee2e-0wbwnj`; no PR unless asked. No model names in commits.
- A build is published only after all tests pass (`build-apk.yml` calls the two test workflows; until then it is a draft). New test classes run by themselves.
- After every app change: wait for CI "Build Sculpzy Android APK" and send the user the APK link.

## Layout
- `android/` app (Compose UI in `ui/`, `Services.kt` = downloads, updater, `RemoteConfig`, `Region`).
- `convert/` model conversion (own TripoSG code in `sg_model.py`); `legal_pages.py` builds `docs/*.html`.
- `docs/` legal texts, `PLAY_RELEASE.md` (store checklist), `ROADMAP.md`, `LEGAL.md`; `docs/future/` holds future tasks (one file each, index in its README).
- Local build works when the Android SDK is at `/opt/android`: `ANDROID_HOME=/opt/android gradle -I android/local-init.gradle -p android :app:testGithubDebugUnitTest --tests '*ScreenshotTest*'` (PNGs in `android/app/build/screenshots`). CI builds and publishes the APK.

## Repositories
- This repo (`Makeo3D`) holds the code and is **public** (since 24.12.2026, so Actions minutes are free): never commit anything private. Each build publishes itself to makeo3d-public (secret `PUBLIC_REPO_TOKEN`). Check builds through git: the `apk-N` tag on the commit, and the `qa-results` / `ui-screenshots` branches (commit message names the sha); logs through the GitHub tools, not the public API.
- `makeo3d-public` holds model releases, app builds, `config.json` (`min_build` switches old builds off), and the legal pages (Pages from `docs/`).
- Copy new model releases with its "Copy a release" workflow.
- Edit legal texts in `android/app/src/main/assets/legal/`, run `convert/legal_pages.py`, copy the html files to makeo3d-public `docs/`. Bump `Settings.TERMS_VERSION` on material changes.
