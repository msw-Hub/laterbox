# 가이드: Task 006 노트북 서버 전원·LAN·업데이트 설정

이 문서는 ROADMAP Task 006을 개발자가 혼자 끝낼 수 있게 정리한 것이다. 목표는 노트북(갤럭시북3 프로, Windows 11 Home)이 유선으로 연결된 채 절전·업데이트로 멈추지 않고 계속 켜져 있게 하는 것이다.

- 근거: PRD IC-04(재부팅), IC-05(Windows 업데이트), IC-06(네트워크), IC-07(전원·발열)
- 어디서: **노트북 서버**. 확인 단계 일부는 개발 PC
- 준비물: USB-C 유선 LAN 어댑터, LAN 선, 충전기, 노트북 거치대
- 명령은 **관리자 PowerShell**에서 실행한다(시작 버튼 우클릭 → 터미널(관리자)).

---

## 1. 유선 LAN 연결과 어댑터 절전 끄기 (IC-06)

1. USB-C LAN 어댑터를 꽂고 공유기와 LAN 선으로 연결한다.
2. 어댑터 이름을 확인한다. `Status`가 `Up`인 유선 어댑터(보통 "이더넷" 또는 "Ethernet")를 찾는다.
   ```powershell
   Get-NetAdapter | Format-Table Name, InterfaceDescription, Status, LinkSpeed
   ```
3. **어댑터 절전 끄기 (화면에서)**: 장치 관리자 → 네트워크 어댑터 → 유선 어댑터 더블클릭 → **전원 관리** 탭 → "전원을 절약하기 위해 컴퓨터가 이 장치를 끌 수 있음" **체크 해제** → 확인.
   - 같은 일을 명령으로 하려면(어댑터가 지원할 때만 동작):
     ```powershell
     Disable-NetAdapterPowerManagement -Name "이더넷"   # 2번에서 확인한 이름
     Get-NetAdapterPowerManagement -Name "이더넷"       # 결과 확인
     ```
4. **USB 선택적 절전 끄기**: USB 어댑터는 USB 절전으로도 끊길 수 있다. 제어판 → 하드웨어 및 소리 → 전원 옵션 → 사용 중인 전원 관리 옵션의 "설정 변경" → "고급 전원 관리 옵션 설정 변경" → **USB 설정 → USB 선택적 절전 모드 설정 → 전원 사용: 사용 안 함**.
   - 이 항목이 안 보이면 Windows가 숨긴 것이다. 3번 설정만으로도 대부분 충분하므로 넘어가고, 확인 단계(6절)에서 끊김이 있으면 다시 본다.
5. 유선 연결이 실제로 쓰이는지 보려면 확인할 때 **Wi-Fi를 끈다.** Wi-Fi가 켜져 있으면 유선이 끊겨도 Wi-Fi로 응답해 문제를 못 찾는다.

## 2. 덮개를 닫아도 절전되지 않게 (IC-07)

1. **화면에서**: 제어판 → 하드웨어 및 소리 → 전원 옵션 → 왼쪽 "덮개를 닫으면 수행되는 작업 선택" → **전원 사용** 열에서 "덮개를 닫으면"을 **아무 것도 안 함**, 같은 화면에서 "절전 단추" 등은 그대로 → 변경 내용 저장.
2. 충전기 연결 상태에서 절전·최대 절전에 들어가지 않게 한다.
   ```powershell
   powercfg /change standby-timeout-ac 0     # 절전 안 함 (전원 사용)
   powercfg /change hibernate-timeout-ac 0   # 최대 절전 안 함 (전원 사용)
   powercfg /change monitor-timeout-ac 10    # 화면만 10분 뒤 끈다 (발열·전력 절약, 서비스에는 영향 없음)
   ```
3. 덮개 동작을 명령으로 확인·설정하려면:
   ```powershell
   powercfg /setacvalueindex SCHEME_CURRENT SUB_BUTTONS LIDACTION 0   # 0 = 아무 것도 안 함
   powercfg /setactive SCHEME_CURRENT
   powercfg /query SCHEME_CURRENT SUB_BUTTONS LIDACTION               # "현재 AC 전원 설정 인덱스: 0x00000000"이면 된다
   ```

## 3. 배터리 보호 켜기 (IC-07)

항상 충전기에 꽂아 두므로 배터리가 100%로 오래 머물면 수명이 줄고 부풀 수 있다.

1. Windows 검색에서 **Samsung Settings**를 연다.
2. **배터리 및 성능(Battery and performance)** → **배터리 보호(Battery protection)** 켜기.
3. 켜지면 작업 표시줄 배터리 아이콘에 하트 표시가 생긴다. 최대 충전이 85%로 제한된다(삼성 안내 기준. 지역·버전에 따라 90%로 안내되는 경우가 있으니 실제 팝업 문구를 확인한다).

## 4. 놓는 방법 (IC-07)

- 상시 운영할 때는 **덮개를 연 채로 거치대에 세워 둔다.** 덮개를 닫으면 키보드 쪽 통풍이 막혀 발열이 커진다. 2절 설정은 실수로 덮개를 닫았을 때 서버가 멈추지 않게 하는 안전장치다.
- 바닥 흡기구를 막지 않는다. 직사광선·난방기 옆은 피한다.

## 5. Windows 업데이트 재부팅 시간 조절 (IC-05)

1. 설정 → Windows 업데이트 → 고급 옵션 → **사용 시간(Active hours)** → "수동"으로 바꾸고 시간을 정한다(최대 18시간).
2. 추천: **08:00 ~ 02:00**. 업데이트 재부팅이 새벽 02:00~08:00에 일어나게 해서, 아침에 개발자가 확인하고 로그인할 수 있게 한다.
   - 이유: 자동 로그인을 쓰지 않으므로(IC-04) 재부팅되면 개발자가 로그인할 때까지 서비스가 멈춘다. 저녁 백업(21:00, NAS는 22:00까지만 켜짐)과 낮 시간 데모를 지키는 쪽이 낫다. 새벽 요약 일괄 처리(01:00~07:00)는 재부팅으로 중단돼도 작업 큐가 이어서 처리한다(2단계 lease 복구).
3. 같은 화면의 "업데이트를 완료하기 위해 다시 시작해야 할 때 알림 받기"를 켜 두면 재부팅 예정을 미리 알 수 있다.

## 6. 자동 로그인을 쓰지 않음 확인과 재부팅 절차 메모 (IC-04)

1. `Win + R` → `netplwiz` 실행 → "사용자 이름과 암호를 입력해야 이 컴퓨터를 사용할 수 있음"이 **체크되어 있으면** 자동 로그인을 쓰지 않는 상태다. 그대로 둔다.
   - 이 체크 상자가 안 보이면 Windows Hello 전용 로그인 옵션이 켜진 경우다. 자동 로그인을 따로 설정한 적이 없으면 그대로 두면 된다.
2. 재부팅 후 할 일을 메모해 둔다(지금은 Docker 설치 전이라 1~2번만 해당, 나머지는 이후 Task에서 채운다).
   1. 노트북에 직접 로그인
   2. Docker Desktop이 자동으로 켜졌는지 확인 (Task 007에서 "로그인 시 시작" 설정)
   3. 서비스 다시 띄우기 (`docker compose up -d`, 6단계 이후)
   4. 외부 주소 접속 확인 (Task 008 이후)

## 7. 제대로 됐는지 확인 (완료 기준)

1. 노트북의 유선 IP를 확인한다.
   ```powershell
   Get-NetIPAddress -AddressFamily IPv4 -InterfaceAlias "이더넷" | Select-Object IPAddress
   ```
2. 노트북 Wi-Fi를 끄고, 충전기를 꽂고, **덮개를 닫는다.**
3. **개발 PC**에서 30분 동안 핑을 보낸다(1초 간격 1800번).
   ```powershell
   ping -n 1800 <노트북 유선 IP>
   ```
4. 끝에 나오는 통계에서 **손실(Lost)이 0**이거나 거의 없으면 통과다. 중간에 "요청 시간이 만료되었습니다"가 이어지면 1절(어댑터 절전)과 2절(덮개 설정)을 다시 확인한다.
5. 확인이 끝나면 덮개를 열고 거치대에 둔다.

> 선택: 공유기 설정에서 노트북 유선 어댑터에 고정 IP(DHCP 예약)를 걸어 두면 IP가 바뀌지 않아 관리가 편하다. PRD 요구사항은 아니다.

## 8. 막혔을 때

| 증상 | 확인할 것 |
|---|---|
| `Get-NetAdapter`에 유선 어댑터가 없다 | 어댑터를 다른 USB-C 포트에 꽂기, 드라이버 설치 여부(장치 관리자의 느낌표) |
| 전원 관리 탭이 없다 | 그 어댑터가 Windows 절전 제어를 지원하지 않는 경우. 4번(USB 선택적 절전)과 핑 확인으로 판단 |
| 덮개를 닫으면 핑이 끊긴다 | 충전기 연결 여부(설정은 "전원 사용" 열에 했는지), `powercfg /query` 결과 |
| Samsung Settings가 없다 | Microsoft Store에서 "Samsung Settings" 설치 |

## 9. 기록할 것 (DEVLOG)

결과를 Claude에게 알려 주면 DEVLOG에 정리한다.

- 설정 항목별 결과: 어댑터 절전 해제 / USB 선택적 절전 / 덮개 동작 / 절전·최대 절전 / 배터리 보호(제한 %) / 사용 시간 / 자동 로그인 미사용
- 핑 확인: 시간(30분), 보낸 수·받은 수·손실 수
- 재부팅 후 절차 메모
- **적지 않는 것**: Windows 계정 비밀번호·PIN

## 출처

- Samsung Galaxy Book 배터리 보호: https://www.samsung.com/za/support/galaxy-battery/galaxy-book-battery/ , 85% 제한 안내: https://www.samsung.com/us/support/troubleshoot/TSG10001493/
- `powercfg`, `Get-NetAdapter`, `Disable-NetAdapterPowerManagement`는 Windows 기본 명령이다. 메뉴 이름은 Windows 11 한국어판 기준이며 업데이트로 이름이 조금 다를 수 있다.
