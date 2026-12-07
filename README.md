# private-block-site

Android 기기의 모바일 Chrome에서, 내가 지정한 도메인에 대한 접속을 로컬 VPN(DNS 필터링) 방식으로 차단하는 개인용 자기관리 앱입니다.

> ⚠️ 자녀/직원 등 타인을 통제하기 위한 도구가 아니며, 우회 불가능한 강제 차단을 제공하지 않습니다. 설정에서 목록을 지우면 즉시 해제됩니다. 강제력이 아니라 자기 선언/가시성에 의존하는 도구입니다. 자세한 배경은 [docs/PROPOSAL.md](docs/PROPOSAL.md) 참고.

## 동작 방식

1. 앱 설정 화면에서 차단하고 싶은 도메인(`youtube.com`, `x.com` 등)을 등록한다.
2. 앱 내 VPN을 켜면 `VpnService` 기반 로컬 VPN이 기기 내에서 DNS 조회(UDP/53)만 가로챈다. DNS 외 트래픽은 그대로 통과한다.
3. 가로챈 DNS 쿼리의 도메인이 차단 목록에 있으면 NXDOMAIN 응답을 돌려줘 연결을 막고, 없으면 평소처럼 업스트림 DNS(8.8.8.8)로 전달한다.
4. 차단된 사이트는 Chrome의 기본 연결 에러 화면으로 표시된다. 별도의 커스텀 차단 페이지/로컬 인증서(CA) 설치는 사용하지 않는다.
5. 목록 수정은 즉시 반영되며, 별도의 지연/확인 절차는 없다.

외부로 전송되는 데이터는 없으며, 차단 목록은 기기 로컬(`SharedPreferences`)에만 저장된다.

## 현재 개발 상태

[docs/PROPOSAL.md](docs/PROPOSAL.md) 9장의 Step 계획 기준으로 Step 1~5(골격 VPN, DNS 쿼리 로깅, 차단 목록 저장 UI, 차단 로직 연결, 포그라운드 서비스 안정화)까지 구현되어 있습니다.

**아직 실기기 테스트는 완료되지 않았습니다.** 에뮬레이터/코드 레벨 검증만 이루어진 상태이며, 실제 휴대폰에서의 Step 6(실기기 통합 테스트) 검증이 남아 있습니다.

## 프로젝트 구조

```
app/src/main/java/com/soohyeokpark/privateblocksite/
├── MainActivity.kt           # VPN 토글, 배터리 최적화 예외 요청, 차단 목록 관리 UI (Jetpack Compose)
├── blocklist/
│   └── BlockListStore.kt     # 차단 목록 로컬 저장 (SharedPreferences, JSON 포맷)
└── vpn/
    ├── BlockVpnService.kt    # VpnService 기반 DNS 필터링 포그라운드 서비스
    ├── DnsMessage.kt         # DNS 쿼리 파싱 / NXDOMAIN 응답 생성
    └── Ipv4UdpPacket.kt      # IPv4/UDP 패킷 파싱 및 생성
```

## 빌드 및 설치

```bash
./gradlew assembleDebug
```

생성된 APK를 사이드로딩으로 개인 휴대폰에 직접 설치합니다(스토어 공개 배포 대상 아님).

- `minSdk` 26 / `targetSdk` 37
- 최초 실행 시 VPN 권한 승인, 알림 권한(Android 13+), 배터리 최적화 제외(선택)가 필요합니다.
- Android 특성상 VPN 연결 시 상태바에 VPN 아이콘이 항상 표시되며 숨길 수 없습니다.

## 알려진 제약

- DoH(DNS over HTTPS) 등 Secure DNS를 사용하면 DNS 레벨 차단이 무력화될 수 있습니다(향후 Step 8에서 보강 예정).
- Android는 동시에 하나의 VPN만 활성화할 수 있어, 다른 VPN 앱과는 함께 사용할 수 없습니다.
- PC/데스크톱 Chrome은 지원 대상이 아닙니다(모바일 Android 전용).

## 라이선스

[MIT](LICENSE)
