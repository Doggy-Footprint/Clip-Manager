# clip-manager

> 이 문서에는 개발에 꼭 필요하지만 코드와 테스트에서는 알 수 없는 정보만 적습니다. 예를 들면 개발 환경, git에 없는 파일, 손으로 해야 하는 절차입니다. API, 모듈 규칙, 명령 목록처럼 코드·빌드 스크립트·`.github/workflows/ci.yml`·`scripts/lint/clip_lint.py`에서 읽을 수 있는 내용은 여기에 옮겨 적지 않습니다.

## 요구 사항

- Android Studio. 빌드에는 Android Studio에 포함된 JBR을 씁니다. SDK와 NDK는 빌드 스크립트가 정한 버전이 첫 빌드 때 자동으로 설치됩니다.
- 호스트 C++ 컴파일러(`c++`), `pkg-config`, FFmpeg 개발 라이브러리(`libavformat`, `libavcodec`, `libswresample`, `libswscale`, `libavutil`), `ffmpeg` CLI. `scripts/test-native.sh`가 씁니다. 일부 테스트가 호스트 FFmpeg에 링크하고, 테스트 입력 파일을 `ffmpeg`로 만듭니다.
  - macOS: `brew install ffmpeg pkg-config`
  - Ubuntu: `sudo apt-get install ffmpeg pkg-config libavformat-dev libavcodec-dev libswresample-dev libswscale-dev libavutil-dev` (CI와 같습니다)

`JAVA_HOME`이 `jlink`가 없는 JRE(예: VS Code Java 확장의 JRE)를 가리키면 빌드가 `jlink executable ... does not exist`로 실패합니다. `gradle/gradle-daemon-jvm.properties`는 JDK 버전만 지정하므로 Gradle이 그 JRE를 고를 수 있고, 한 번 뜬 데몬은 `JAVA_HOME`을 바꿔도 재사용됩니다. JBR을 지정하고 데몬을 내리세요.

```bash
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
./gradlew --stop
```

## git에 없는 파일

| 경로 | 내용 | 얻는 방법 |
|---|---|---|
| `feature/video-player/src/main/jniLibs/<abi>/` | `feature/video-player/src/main/cpp/CMakeLists.txt`가 링크하는 FFmpeg `.so`와 `libc++_shared.so`. `<abi>`는 `app/build.gradle.kts`의 `abiFilters`마다 하나 | ffmpeg-kit `6.0-2.LTS` full-gpl aar 안의 `jni` 폴더에서 같은 ABI 디렉터리의 파일을 꺼냅니다. 이 aar는 Maven Central과 GitHub 릴리스에서 모두 내려갔으므로 로컬 사본을 보관하세요. |
| `feature/video-player/src/main/cpp/include/` | aar와 같은 버전의 FFmpeg 헤더 | `./scripts/fetch-ffmpeg-headers.sh` |
| `keystore.properties`, `release.jks` | 릴리스 서명 정보 | 아래 [릴리스 서명](#릴리스-서명) |
| `.env` | 로컬 환경 변수 | — |

`.so`가 없으면 APK 빌드가 링크 단계에서 실패합니다. CI는 `.so`를 받을 곳이 없어서 APK를 빌드하지 못하므로, 네이티브 코드나 앱 동작을 바꿨다면 로컬에서 빌드해 확인하세요.

Gradle 빌드가 설치하는 `post-checkout`, `post-merge` 훅은 브랜치를 checkout하거나 merge할 때마다 `scripts/sync-worktree-files.sh`를 실행합니다. 이 스크립트는 `.worktreeinclude`에 적힌 경로 중 없는 것을 채웁니다. 모듈을 옮긴 경우처럼 같은 checkout 안에 모듈 기준 경로(예: `src/main/jniLibs`)가 같은 git 무시 경로가 하나 있으면 그것을 새 경로로 옮기고, 없으면 메인 worktree에서 복사합니다. 후보가 둘 이상이면 아무것도 바꾸지 않고 후보를 출력합니다. 모듈 안 경로인데 후보가 없으면 빠졌다고 출력하고, `.env` 같은 루트 파일은 없어도 조용히 넘어갑니다. 네이티브 파일이 있는 모듈을 만들거나 옮길 때는 `.worktreeinclude`에 그 경로만 적으면 됩니다. 훅이 아직 없으면 이 스크립트를 직접 실행하세요.

## 에뮬레이터 (AVD)

동작 확인에는 1280x800 가로 태블릿 AVD `clip_tablet_1280x800`을 씁니다. Apple Silicon Mac은 `arm64-v8a`, Intel Mac은 `x86_64` 이미지를 받습니다. `sdkmanager`가 없으면 Android Studio SDK Manager에서 "Android SDK Command-line Tools"를 설치하세요.

```bash
SDK=~/Library/Android/sdk
$SDK/cmdline-tools/latest/bin/sdkmanager "emulator" "system-images;android-35;google_apis;arm64-v8a"
echo no | $SDK/cmdline-tools/latest/bin/avdmanager create avd \
  -n clip_tablet_1280x800 -k "system-images;android-35;google_apis;arm64-v8a" -d pixel_c
C=~/.android/avd/clip_tablet_1280x800.avd/config.ini
sed -i '' -E 's/^hw.lcd.width=.*/hw.lcd.width=1280/; s/^hw.lcd.height=.*/hw.lcd.height=800/; s/^hw.lcd.density=.*/hw.lcd.density=160/; s/^hw.initialOrientation=.*/hw.initialOrientation=landscape/' $C
$SDK/emulator/emulator -avd clip_tablet_1280x800 &
```

앱은 파일 전체 접근 권한이 있어야 목록을 보여 줍니다. 설치한 뒤 adb로 허용하세요.

```bash
adb shell appops set com.doggy.clip_manager MANAGE_EXTERNAL_STORAGE allow
```

API 29 이하 AVD에는 이 appop이 없습니다. 대신 읽기와 쓰기 권한을 둘 다 허용하세요. 둘 중 하나라도 없으면 앱은 권한이 없는 것으로 봅니다.

```bash
adb shell pm grant com.doggy.clip_manager android.permission.READ_EXTERNAL_STORAGE
adb shell pm grant com.doggy.clip_manager android.permission.WRITE_EXTERNAL_STORAGE
```

API 29 이하에서는 `pm clear`가 이 권한도 회수합니다. 앱 데이터를 지운 뒤에는 다시 허용하세요.

기본 AVD에는 이동식 저장소가 없습니다. SD 카드 루트와 저장소별 휴지통을 확인하려면 가상 SD 카드를 붙이고, 끝나면 떼세요.

```bash
adb shell sm set-virtual-disk true
adb shell sm set-virtual-disk false
```

에뮬레이터의 MediaCodec 디코더(`c2.goldfish.*`)는 물리 기기와 동작이 다르고, 에뮬레이터는 오디오 출력을 블루투스나 유선 이어폰으로 바꿀 수 없습니다. HW 디코딩, A/V sync, seek 지연, 오디오 출력 장치 전환, 블루투스 오디오 지연은 실기기에서 확인합니다. seek은 아래 절처럼 잽니다.

## 실기기 seek 측정

seek 뒤 화면에 나오는 프레임과 걸리는 시간은 실제 디코더에서만 확인할 수 있습니다. 화면에 1/100초 카운터가 찍힌 MPEG-TS를 keyframe 간격 2초, 10초로 만들어 기기에 넣습니다.

```bash
for g in 2 10; do
  ffmpeg -f lavfi -i "testsrc=size=1920x1080:rate=30:duration=600:decimals=2" \
         -f lavfi -i "sine=frequency=880:beep_factor=4:sample_rate=48000:duration=600" \
         -c:v libx264 -preset veryfast -b:v 6M -g $((g*30)) -keyint_min $((g*30)) -sc_threshold 0 -pix_fmt yuv420p \
         -c:a aac -b:a 128k -ac 2 -f mpegts seek_gop${g}s.ts
done
adb shell mkdir -p /sdcard/test && adb push seek_gop2s.ts seek_gop10s.ts /sdcard/test/
```

seek bar를 탭하거나 드래그한 손을 떼면 카운터가 목표 시각의 값을 보여야 하고, 프레임이 나오지 않는 경우가 없어야 합니다. 예를 들어 GOP 10초 파일에서 438초를 탭하면 430.00이 아니라 438.00 근처가 보여야 합니다. 드래그하는 동안의 미리보기만 목표 이전 keyframe 값을 보여 줍니다. 지연을 수치로 재려면 `adb shell screenrecord`로 녹화해 thumb가 움직인 프레임부터 카운터가 바뀐 프레임까지 셉니다. 지연에는 keyframe부터 목표까지 디코딩하는 시간이 들어가므로, GOP 10초 파일의 지연이 GOP 2초 파일보다 깁니다.

## 릴리스 서명

리포지토리 루트에 `keystore.properties`를 두면 릴리스 APK에 서명합니다. 없으면 기기에 설치할 수 없는 `app-release-unsigned.apk`가 만들어집니다.

```properties
storeFile=release.jks
storePassword=...
keyAlias=...
keyPassword=...
```

```bash
keytool -genkeypair -v -keystore release.jks -alias clip-manager -keyalg RSA -keysize 4096 -validity 10000
```

## 저장소 밖의 확장 모듈

앱 저장소를 고치지 않고 기능을 넣으려면 `local.properties`에 확장 모듈 디렉터리를 지정합니다. 그 아래에서 `build.gradle.kts`가 있는 하위 디렉터리마다 `:ext:<디렉터리명>`으로 include되어 `:app`에 들어갑니다. 확장 지점은 `core/extension-api`에 있고, `feature/` 아래 모듈이 모두 같은 방식으로 등록하므로 예제로 쓸 수 있습니다.

```properties
extensionModules.dir=/path/to/extensions
```

테스트를 돌리는 Gradle 실행에서는 확장 모듈을 include하지 않습니다. 로컬에만 있는 확장 때문에 테스트 결과가 개발자마다 달라지지 않게 하려는 것입니다.
