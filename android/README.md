# KT 괴산점 가망고객 (Android APK)

괴산점 가망고객 밴드 웹앱(`https://tkfqjf0314-stack.github.io/goesan-band-manager/`)을
안드로이드 앱으로 감싼 앱입니다. **기본은 화면 캡처(스크린샷)·화면 녹화·최근 앱 미리보기를 막고,
관리자 모드에서만 캡처를 허용**합니다.

| 항목 | 값 |
| --- | --- |
| 앱 이름 | `KT 괴산점 가망고객` |
| 패키지 | `com.ktgoesan.band` |
| 버전 | 1.0.8-g1 (versionCode 2) — 2026-12-01 칠금점 1.0.8 기능 이식 |
| 최소 안드로이드 | 7.0 (API 24) |
| 로드 주소 | `https://tkfqjf0314-stack.github.io/goesan-band-manager/` |
| User-Agent 식별자 | `... KTGoesanBandApp/1.0` |
| 결과물 | `apk/kt-band.apk` |

## 웹 ↔ 앱 다리 (`window.KTBandBridge`)

| 함수 | 하는 일 |
| --- | --- |
| `setCaptureAllowed(true\|false)` | 관리자 모드일 때만 `FLAG_SECURE` 를 풀고, 직원 화면·자동 잠금이면 즉시 다시 가립니다. 앱이 뒤로 가면(`onPause`) 관리자 모드였어도 다시 가리고, 돌아오면(`onResume`) 마지막 상태를 되살립니다. |
| `notify(title, body)` | 폰 상단 알림(채널 `band_now`). 직원 활동·완료·메모·댓글 등록 알림. |
| `scheduleAlarm(date, time, title, body)` | 사전예약 알람. `date`=`YYYY-MM-DD`, `time`=`HH:MM`. **앱이 꺼져 있어도 울립니다.** |
| `saveFile(name, mime, base64)` | JSON 내보내기를 `다운로드/KT괴산점가망고객/` 에 저장 |
| `toast(message)` · `appVersion()` | 화면 안내·버전 |

알람은 `AlarmManager.setExactAndAllowWhileIdle` 로 걸고, 건 목록은 SharedPreferences 에 남겨
**재부팅·앱 업데이트(`BootReceiver`) 뒤에 다시 겁니다.** 시각이 되면 `AlarmReceiver` 가
채널 `band_alarm`(IMPORTANCE_MAX)으로 알림을 띄웁니다.
안드로이드 12 이하는 정확 알람을 그대로 쓰고, 13 이상에서 정확 알람 권한이 없으면
`setAndAllowWhileIdle` 로 물러섭니다(몇 분 늦을 수 있음).

## 카메라·파일 첨부

`<input type="file" accept="image/*" capture="environment">` 를 누르면
**앨범에서 고르기 / 그 자리에서 카메라로 찍기** 선택창이 뜹니다.

- 촬영본은 앱 캐시 `captures/` 에 저장하고 `CaptureProvider`(`com.ktgoesan.band.files`)로 카메라 앱에 넘깁니다
  — 카메라 권한을 선언하지 않아 런타임 권한 요청이 없습니다.
- 그 밖의 파일 선택은 시스템 파일 선택기(SAF)를 씁니다(백업 JSON 가져오기 등).

## 캡처 차단

1. `MainActivity.onCreate()` 에서 **무조건** `FLAG_SECURE` 를 켭니다.
2. 웹이 `window.KTBandBridge.setCaptureAllowed(true|false)` 로 상태를 알려 줍니다
   (관리자 PIN 통과 = true, 직원 모드·10분 자동 잠금·로그아웃 = false).
3. 앱이 뒤로 가면 다시 가리고 돌아오면 마지막 상태를 되살립니다.
4. 인쇄·PDF 저장은 막지 않습니다.

## 아이콘

흰 바탕 + KT 공식 `kt` 마크(블랙·레드) + 빨간 알약 `괴산점` + 검정 `가망고객밴드`.

- 원본: `android/tools/icon-master-512.png`(레거시 카드) · `icon-foreground-512.png`(adaptive 전경)
- 아래 글자만 다시 그리기: `python3 android/tools/band_icon.py` (Noto Sans CJK KR 필요)
- 알약 글자 바꾸기: `python3 android/tools/rebadge.py "괴산점"`
- 밀도별 생성: `python3 android/tools/make_icons.py android/app/src/main/res`
- PWA 아이콘(`icons/*.png`)은 매장명이 없는 KT BAND 그림이라 그대로 씁니다.

## 빌드

이 저장소에는 GitHub Actions 워크플로가 없습니다. **PC(JDK 17 + Android SDK)에서 직접 빌드**해
`apk/kt-band.apk` 로 올리는 방식입니다.

```bash
export JAVA_HOME=<JDK 17> ANDROID_HOME=<Android SDK>
cd android
gradle assembleRelease      # gradle wrapper(gradlew)는 없습니다
cp app/build/outputs/apk/release/app-release.apk ../apk/kt-band.apk
```

**서명 키**: 릴리스도 debug keystore 로 서명합니다(`android/.keystore/kt-debug.keystore`, 자동 생성, git 제외).
이미 배포된 앱 위에 덮어 설치하려면 `KT_DEBUG_KEYSTORE=<keystore 경로>` 로 **같은 키**를 지정해야 합니다.
키를 잃으면 기존 앱을 지우고 설치해야 하고, 기기 저장 데이터가 초기화됩니다.
