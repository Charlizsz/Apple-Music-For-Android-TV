# Release notes / 版本说明

## AMATV 3.0-V85-RC4

- 中文歌词保留原文，隐藏重复的简体译文。混唱中的英文行仍可显示官方中文翻译。
- 独立背景人声的括号译文移到对应小字下方，主唱行保留自己的译文。版本号 124。

## AMATV 3.0-V85-RC3

- 仅显示 Apple Music 返回且能按行匹配的中文译文。未匹配的行只显示原文，不再向外部翻译服务发送歌词。罗马音与日语注音仍在本地处理。
- 沿用 RC2 的 Apple Music 桌面名称、包名及签名，版本号 123。

## AMATV 3.0-V85-RC1

- 顶栏支持遥控器左右移动焦点，按确定后切页。搜索、资料库与相似艺人使用统一的圆形头像焦点动画。
- 艺人页支持全屏动态背景、专属字标、九首热门歌曲、歌单和可展开简介，具体内容取决于 Apple 提供的素材。
- 简体中文歌词优先使用 Apple 的逐行译文。翻译默认关闭，开启后缺少译文时可将歌词发送至已配置的代理或 Google 翻译。罗马音使用本机词典。
- 修复资料库歌曲加入歌单、电台恢复、播放中断续播和推荐单曲信息缺失。曲库地区跟随账号，无法识别时默认美区。受限曲目保留所选版本。
- 安装标识与 Test 10 相同，版本号 121。此候选版使用本地测试签名，其他开发环境自行构建的 APK 通常无法覆盖安装。

## V84 Release

修复已知问题。

[Download V84 / 下载 V84](https://github.com/lavande16/Apple-Music-For-Android-TV/releases/tag/v84)

---

> Historical upstream notes below describe an earlier v1.2 snapshot; they are not the V84 release notes and may not reflect current behavior.

# Apple Music TV — v1.2

- A big one. Standalone on-device playback is now the default, radio plays, and the whole Now Playing / Browse experience got a facelift.

*🎵 Playback & Audio*
Fully standalone by default — catalog, library, search, lyrics, artwork and on-device audio decryption, no computer needed.
Dead library songs now play — obscure/matched tracks that used to skip instantly fall back to the catalog copy on-device automatically.
Live radio — Apple Music 1 / Hits / Country and station shows play, with live in-band track metadata, a LIVE badge, and per-station lyric offset.
Radio stations — station cards play their rolling queue (cracked Apple's next-tracks endpoint).
Volume leveling — optional RMS auto-gain so quiet masters aren't buried.
Gapless & crossfade — same-album tracks stay gapless; everything else crossfades (tunable 1–15s).
Add to Library / Add to Playlist from the song menu.

*📺 Now Playing*
Dynamic background — fluid color backdrop extracted live from the album art, beat-reactive (Normal / Strong / Insane), with motion (animated) covers.
Projector mode — a calmer, slower ambient backdrop for the big screen.
Screensaver — kicks in when idle so nothing burns in.
Big-screen lyrics — full-screen, word-by-word synced lyrics with adjustable size.
Scrub bar, sleep timer, shuffle/repeat, go-to-artist/album in the transport menu.

*🎬 Music Videos*
Music videos and interviews play, grouped ("Music Videos", "Behind the Songs"), and now show on artist pages.
Fixed the secure-surface bleed, HDCP quality traps, and A/V lip-sync.

*🗂️ Library — revamped*
Left sidebar categories (Playlists / Albums / Artists / Songs), modernized.
Sort via a round popup button — by name / artist / date, ascending/descending, remembered per playlist.
Pin playlists to the top; instant load from cache.

*🔎 Browse & Listen Now*
Menu revamp — real Apple editorial shelves: Top Picks for You hero, the Featured "New" spotlight, Find Your Mood, genre/mood/decade tiles, "More to Explore".
Personalization no longer vanishes during Apple's recommendation outages.
Search — songs, categories, curators, multirooms, and editorial links.
Loading skeletons that match the real layout.

*⚙️ Settings — revamped*
Reorganized Dev/Settings: background mode, orb speed, lyrics size, rounded/square art, motion toggle, reduce motion, Low Power Mode, beat intensity, crossfade, standalone toggle, PC server IP, and the in-app updater.

*⚡ Performance*
Smoother scrolling — motion covers wait before animating; background logging no longer stalls menus.
Off-main-thread Home cache, capped bitmap memory, RGB_565 palette.

*🐛 Fixes*
Grey Now Playing background on colorful covers; missing-artwork songs get their own color.
Editorial playlists showing "no songs"; double failure toasts; per-tab back-stack memory (every tab returns to its last page).
Dev → Re-check Server / Refresh now actually reload Listen Now.
Removed non-playable radio-show cards from Browse.
