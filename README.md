# NEMESIS Material Theme

기아 EV6 Gen5W(daudioplus) 헤드유닛을 위한 머티리얼 디자인 테마 런처입니다.
순정 앱은 그대로 두고 **별도의 머티리얼 UI 화면**으로 주요 기능을 다시 구성했습니다.

- **대상 기기**: KIA EV6 Gen5W (Android 4.4.2 / API 19, Telechips, 1920×720)
- **버전**: 0.1.0
- **디자인**: NEMESIS 다크 머티리얼

## 런처 구성

### 자체 머티리얼 화면
순정 브로드캐스트·인터페이스에 연결해 직접 만든 화면입니다.

| 화면 | 설명 |
|------|------|
| 자연의 소리 | 12종 사운드 picker, 재생/볼륨 |
| 뮤직 | 블루투스 오디오 재생 상태·메타데이터 |
| 라디오 | 주파수·RDS 방송국명·DAB/SXM |
| 설정 | 멀티 스트림 볼륨, 해상도 등 정보 |
| 블루투스 | 페어링 목록, 길게 눌러 해제 |
| 공조 | 듀얼 온도존·팬·열선 제어 |
| EV | SOC·주행가능거리·충전시간·주행모드 |
| 날씨 | 순정 날씨 데이터 수신 |
| 전화 | 최근 통화 ↔ 연락처 전환 |
| 프로필 | 프로필 추가·삭제·전환 |
| 음성 메모 | 녹음·재생·삭제 |
| 알림 | 실시간 알림 피드 |
| 발렛 | 발렛 상태 표시(PIN 변경은 순정 위임) |
| 음성인식 | 음성 다이얼로그 시작 |
| 스포츠 | 순정 스포츠 앱 연동 |
| IoT | 커넥티드 기기 목록·토글 |
| NaviChrome | 내비 크롬 설정 |

### 순정 앱 실행 타일
재구현하지 않고 순정 앱을 그대로 실행하는 타일입니다.

폰 프로젝션 · 빌트인 캠 · 내비게이션 · DMB · USB 비디오 · 뮤직 스트리밍 · 카카오 i · 뒷좌석 · 차량 설정 · 내 차 찾기

## 설치 (NEMESIS USB 배포)

1. 테마 APK 빌드: `./gradlew :app:assembleDebug`
2. 아래 구조로 NEMESIS 설치 패키지를 구성한다.
3. 패키지를 FAT32로 포맷한 USB 메모리에 복사한다.
4. USB를 EV6 헤드유닛에 연결하면 NEMESIS 설치 메뉴에서 인식된다.

### USB 디렉토리 구조

```
USB 루트/
├── NEMESIS.data                          # USB에 담긴 패키지 목록 (type=list)
└── packages/
    ├── nemesis.material-0.1.0.zip        # 배포 패키지 (zip)
    └── nemesis.material-0.1.0/           # zip 내용 (압축 해제 형태)
        ├── NEMESIS.data                  # 패키지 매니페스트 (id·name·app 항목)
        ├── app/
        │   └── nemesis-material.apk      # 빌드한 테마 APK
        └── scripts/
            └── postinstall.sh            # (선택) 설치 후 처리
```

**USB 루트 `NEMESIS.data`**
```ini
[nemesis]
version=1.1
type=list

[package.0]
path=packages/nemesis.material-0.1.0.zip
name=NEMESIS Material Theme
short-desc=KIA EV6 Gen5W material launcher
published=2026-12-02
```

**패키지 `NEMESIS.data`**
```ini
[nemesis]
version=1.1
id=nemesis.material
name=NEMESIS Material Theme
package-version=0.1.0
type=application
os=any
models=any

[app.0]
kind=apk
path=app/nemesis-material.apk
package=com.oneironautiks.material
component=com.oneironautiks.material/com.oneironautiks.material.HomeActivity
```

---

<sub>* 본 프로젝트는 AI Agent를 활용하여 개발되었습니다.</sub>
