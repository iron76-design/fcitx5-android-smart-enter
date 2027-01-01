# fcitx5-android

[Fcitx5](https://github.com/fcitx/fcitx5) input method framework and engines ported to Android.

## 智能回车（本 fork）

本仓库是 [fcitx5-android](https://github.com/fcitx5-android/fcitx5-android) 的个人 fork，增加可选的「智能回车」：聊天应用里回车键变成发送键，可按应用列表生效，也可对所有应用生效。可选的无障碍服务会在按下回车时点击应用自己的发送按钮。

- 在「设置 → 虚拟键盘 → 智能回车」选择「所有应用（自动识别聊天框）」，新装的应用也会参与识别。升级保留已有开关和列表。
- v2.6 优先执行输入框声明的发送动作。其他文本框按回车时检查当前编辑区，优先使用明确的发送按钮。无标签图标需要聊天场景、非空草稿和符合条件的位置。目标有歧义时不猜测。搜索、密码、网址等输入框和其他明确的键盘动作仍由应用处理。
- 在系统无障碍设置中启用「Fcitx5 智能回车」。Android 13 及以上若开关不可用，先到应用信息页允许「受限设置」。
- 长按回车插入换行。
- 在 X 里回复评论时，智能回车会点回复栏顶部的「回复 / 发布」，不会点帖子右上角的「更多」菜单。
- 在 TikTok（`com.zhiliaoapp.musically`、`com.ss.android.ugc.trill`）和抖音（`com.ss.android.ugc.aweme`）的视频评论框里，回车会点评论旁的发送按钮（发送 / 发布评论 / Post comment，或输入框右侧的箭头），不会插入换行。TikTok Tako（应用里的 AI 对话）也一样：回车点输入框右下角的圆形向上箭头，不会在草稿里换行。长按回车仍然换行。更新后如果无障碍里原来已经开过「Fcitx5 智能回车」，关掉再开一次，系统才会允许点这个箭头。
- 诊断模式默认关闭。打开后，找不到发送按钮时会把应用包名、控件位置及匹配分类写到 `Download/fcitx5-smart-enter-dump-*.txt`。

隐私：应用没有 `INTERNET` 权限。无障碍辅助只在按下回车时动作，不保存任何内容。诊断模式默认关闭，不写入输入文字、按钮原文或描述。

签名与官方版不同，必须替换官方应用，不能覆盖安装。Rime 等插件须用同一把密钥编译，才能被本应用加载。

## Smart Enter (this fork)

This is a personal fork of [fcitx5-android](https://github.com/fcitx5-android/fcitx5-android). It adds an opt-in Smart Enter feature: the return key becomes a Send key in chat apps, for a per-app list or for all apps. An optional accessibility service clicks the app's own send button when Enter is pressed.

- Choose Settings → Virtual keyboard → Smart Enter → All apps (detect chat fields). New apps are covered without changing the list. Existing opt-in and list preferences are preserved.
- v2.6 uses declared Send actions first. Otherwise it looks for explicit controls near the focused editor. An unlabelled icon needs chat context, a nonempty draft and matching geometry. Ambiguous matches do not trigger a tap. Search, passwords, URLs and other declared keyboard actions keep their normal behaviour.
- Turn on "Fcitx5 Smart Enter" in Android accessibility settings. On Android 13 and later, if the switch is unavailable, allow restricted settings on the app info page.
- Long-press Enter to insert a newline.
- In the X app, a reply is sent with the Reply/Post button (回复 / 发布) in the composer toolbar. Smart Enter does not open the post's overflow menu.
- In a TikTok (`com.zhiliaoapp.musically`, `com.ss.android.ugc.trill`) or Douyin (`com.ss.android.ugc.aweme`) video comment box, Enter clicks the comment's send control (Post comment / 发送 / 发布评论, or the arrow at the right of the field) instead of inserting a newline. The same applies to TikTok Tako, the in-app AI chat: Enter taps the round up-arrow at the bottom-right of the composer. Long-press Enter still inserts a newline. If "Fcitx5 Smart Enter" was already on in accessibility settings, turn it off and on once after updating so the system allows that tap.
- Diagnostic mode is off by default. When it is on and no send button is found, the package name, control positions and match categories are written to `Download/fcitx5-smart-enter-dump-*.txt`.

Privacy: the app has no `INTERNET` permission. The accessibility helper acts only when Enter is pressed and stores nothing. Optional diagnostics omit raw text and content descriptions.

The package must replace the official app (different signature, so it cannot be installed over it). Plugins such as Rime must be built with the same signing key.

## Download

[<img src="https://github.com/rubenpgrady/get-it-on-github/raw/refs/heads/main/get-it-on-github.png" alt="Git it on GitHub" width="207" height="80">](https://github.com/fcitx5-android/fcitx5-android/releases/latest)
[<img src="https://fdroid.gitlab.io/artwork/badge/get-it-on.png" alt="Get it on F-Droid" width="207" height="80">](https://f-droid.org/packages/org.fcitx.fcitx5.android)
[<img alt="Get it on Google Play" src="https://play.google.com/intl/en_us/badges/static/images/badges/en_badge_web_generic.png" width="207" height="80">](https://play.google.com/store/apps/details?id=org.fcitx.fcitx5.android)

You can also download the **latest CI build** on our Jeninks server: [![build status](https://img.shields.io/jenkins/build.svg?jobUrl=https://jenkins.fcitx-im.org/job/android/job/fcitx5-android/)](https://jenkins.fcitx-im.org/job/android/job/fcitx5-android/)

> [!NOTE]
> APKs downloaded from GitHub Release/F-Droid/Jenkins have the same signature, which means they're compatible when upgrading, but Google Play's do not.
> <details>
> <summary>(click here for detailed signature info)</summary>
> <ul>
> <li>Package Name: <code>org.fcitx.fcitx5.android</code></li>
> <li>Certificate SHA-256 fingerprint:</li>
> <ul>
> <li>GitHub Release/Jenkins/F-Droid</li>
> <code>E4:DB:1E:9E:DF:F1:36:29:D0:7D:E4:BB:F8:16:5F:E9:BD:85:57:AB:55:09:26:72:DA:8E:40:DB:E4:84:EC:D7</code>
> <li>Google Play</li>
> <code>06:53:6F:F6:E8:76:C0:14:E1:4B:44:6F:61:FA:2B:80:9E:06:67:39:A1:D1:17:0D:0A:7A:89:88:4C:48:00:33</code>
> </ul>
> </ul>
> </details>

In case you want Fcitx5 on other platforms: [macOS](https://github.com/fcitx-contrib/fcitx5-macos), [iOS](https://github.com/fcitx-contrib/fcitx5-ios), [HarmonyOS](https://github.com/fcitx-contrib/fcitx5-harmony), [ChromeOS](https://github.com/fcitx-contrib/fcitx5-chrome), [Windows](https://github.com/fcitx-contrib/fcitx5-windows); or [try Fcitx5 in the browser](https://fcitx-contrib.github.io/online/index.html)

## Project status

### Supported Languages

- English (with spell check)
- Chinese
  - Pinyin, Shuangpin, Wubi, Cangjie and custom tables (built-in, powered by [fcitx5-chinese-addons](https://github.com/fcitx/fcitx5-chinese-addons))
  - Zhuyin/Bopomofo (via [Chewing Plugin](./plugin/chewing))
  - Jyutping (via [Jyutping Plugin](./plugin/jyutping/), powered by [libime-jyutping](https://github.com/fcitx/libime-jyutping))
- Vietnamese (via [UniKey Plugin](./plugin/unikey), supports Telex, VNI and VIQR)
- Japanese (via [Anthy Plugin](./plugin/anthy))
- Korean (via [Hangul Plugin](./plugin/hangul))
- Sinhala (via [Sayura Plugin](./plugin/sayura))
- Thai (via [Thai Plugin](./plugin/thai))
- Generic (via [RIME Plugin](./plugin/rime), supports importing custom schemas)

### Implemented Features

- Virtual Keyboard (layout not customizable yet)
- Expandable candidate view
- Clipboard management (plain text only)
- Theming (custom color scheme, background image and dynamic color aka monet color after Android 12)
- Popup preview on key press
- Long press popup keyboard for convenient symbol input
- Symbol and Emoji picker
- Plugin System for loading addons from other installed apk
- Floating candidates panel when using physical keyboard

### Planned Features

- Customizable keyboard layout
- More input methods (via plugin)

## Screenshots

|拼音, Material Light theme, key border enabled|自然码双拼, Pixel Dark theme, key border disabled|
|:-:|:-:|
|<img src="https://github.com/fcitx5-android/fcitx5-android/assets/13914967/bd429247-62d9-4c78-bab8-70ef3ce47588" width="360px">|<img src="https://github.com/fcitx5-android/fcitx5-android/assets/13914967/3ae969c1-7ed0-4f92-a5df-19dc8c90a8c3" width="360px">|

|Emoji picker, Pixel Light theme, key border enabled|Symbol picker, Material Dark theme, key border disabled|
|:-:|:-:|
|<img src="https://user-images.githubusercontent.com/13914967/202181845-6a5f6bb2-a877-468c-851a-fd7e66e64ed4.png" width="360px">|<img src="https://user-images.githubusercontent.com/13914967/202181861-dd253439-1d5e-4f5f-9535-934f28796a6b.png" width="360px">|

## Get involved

Trello kanban: https://trello.com/b/gftk6ZdV/kanban

Matrix Room: https://matrix.to/#/#fcitx5-android:mozilla.org

Discuss on Telegram: [@fcitx5_android_group](https://t.me/fcitx5_android_group) ([@fcitx5_android](https://t.me/fcitx5_android) originally)

## Build

### Dependencies

- Android SDK Platform & Build-Tools 35.
- Android NDK (Side by side) 25 & CMake 3.22.1, they can be installed using SDK Manager in Android Studio or `sdkmanager` command line.
- [KDE/extra-cmake-modules](https://github.com/KDE/extra-cmake-modules)
- GNU Gettext >= 0.20 (for `msgfmt` binary; or install `appstream` if you really have to use gettext <= 0.19.)

### How to set up development environment

<details>
<summary>Prerequisites for Windows</summary>

- Enable [Developer Mode](https://learn.microsoft.com/en-us/windows/apps/get-started/enable-your-device-for-development) so that symlinks can be created without administrator privilege.

- Enable symlink support for `git`:

    ```shell
    git config --global core.symlinks true
    ```

</details>

First, clone this repository and fetch all submodules:

```shell
git clone git@github.com:fcitx5-android/fcitx5-android.git
git submodule update --init --recursive
```

Install `extra-cmake-modules` and `gettext` with your system package manager:

```shell
# For Arch Linux (Arch has gettext in it's base meta package)
sudo pacman -S extra-cmake-modules

# For Debian/Ubuntu
sudo apt install extra-cmake-modules gettext

# For macOS
brew install extra-cmake-modules gettext

# For Windows, install MSYS2 and execute in its shell (UCRT64)
pacman -S mingw-w64-ucrt-x86_64-extra-cmake-modules mingw-w64-ucrt-x86_64-gettext
# then add C:\msys64\ucrt64\bin to PATH
```

Install Android SDK Platform, Android SDK Build-Tools, Android NDK and cmake via SDK Manager in Android Studio:

<details>
<summary>Detailed steps (screenshots)</summary>

**Note:** These screenshots are for references and the versions in them may be out of date.
The current recommended versions are recorded in [Versions.kt](build-logic/convention/src/main/kotlin/Versions.kt) file.

![Open SDK Manager](https://user-images.githubusercontent.com/13914967/202184493-3ee1546b-0a83-4cc9-9e41-d20b0904a0cf.png)

![Install SDK Platform](https://user-images.githubusercontent.com/13914967/202184534-340a9e7c-7c42-49bd-9cf5-1ec9dcafcf32.png)

![Install SDK Build-Tools](https://user-images.githubusercontent.com/13914967/202185945-0c7a9f39-1fcc-4018-9c81-b3d2bf1c2d3f.png)

![Install NDK](https://user-images.githubusercontent.com/13914967/202185601-0cf877ea-e148-4b88-bd2f-70533189b3d4.png)

![Install CMake](https://user-images.githubusercontent.com/13914967/202184655-3c1ab47c-432f-4bd7-a508-92096482de50.png)

</details>

### Trouble-shooting

- Android Studio indexing takes forever to complete and cosumes a lot of memory.

    Switch to "Project" view in the "Project" tool window (namely the file tree side bar), right click `lib/fcitx5/src/main/cpp/prebuilt` directory, then select "Mark Directory as > Excluded". You may also need to restart the IDE to interrupt ongoing indexing process.

- Gradle error: "No variants found for ':app'. Check build files to ensure at least one variant exists." or "[CXX1210] <whatever>/CMakeLists.txt debug|arm64-v8a : No compatible library found"

    Examine if there are environment variables set such as `_JAVA_OPTIONS` or `JAVA_TOOL_OPTIONS`. You might want to clear them (maybe in the startup script `studio.sh` of Android Studio), as some gradle plugin treats anything in stderr as errors and aborts.

## Nix

Appropriate Android SDK with NDK is available in the development shell.  The `gradlew` should work out-of-the-box, so you can install the app to your phone with `./gradlew installDebug` after applying the patch mentioned above. For development, you may want to install the unstable version of Android Studio, and point the project SDK path to `$ANDROID_SDK_ROOT` defined in the shell. Notice that Android Studio may generate wrong `local.properties` which sets the SDK location to `~/Android/SDK` (installed by SDK Manager). In such case, you need specify `sdk.dir` as the project SDK in that file manually, in case Android Studio sticks to the wrong global SDK.
