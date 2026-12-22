# 가이드: Task 006 노트북 서버 전원·Wi-Fi 설정 (필요할 때만 켜기)

이 문서는 ROADMAP Task 006을 개발자가 혼자 끝낼 수 있게 정리한 것이다. 노트북(갤럭시북3 프로, Windows 11 Home)은 프로젝트가 끝난 뒤에도 개인용으로 쓴다. 그래서 **기본 설정은 바꾸지 않고**, 서버로 켜 둘 때만 쓰는 **프로젝트 전용 전원 관리 옵션 하나**를 만든다.

- 근거: PRD 1장(배포), IC-04(재부팅), IC-05(Windows 업데이트), IC-06(네트워크), IC-07(전원·발열), 11장(상시 운영 안 함)
- 갱신: 2026-12-22 (서비스를 켜고 끄는 명령을 배포 가이드로 연결)
- 결정(2026-12-11): 노트북은 **필요할 때와 포트폴리오 시연 때만** 서버로 켠다. 꺼져 있으면 공개 주소에 접속되지 않으며, 이 한계는 README에 적는다.
- 어디서: **노트북**. 확인 단계 일부는 개발 PC
- 준비물: 충전기, 노트북 거치대(서버로 켜 둘 때)

**바꾸지 않는 것**: 지금 쓰는 전원 관리 옵션(SAMSUNG MODE 등)의 값, 덮개를 닫으면 수행되는 작업(기본: 절전), Windows 업데이트 사용 시간, Wi-Fi 드라이버 설정. 이 노트북의 평소 동작은 그대로다.

---

## 1. Wi-Fi 확인 (IC-06)

Wi-Fi는 평소 쓰던 연결을 그대로 쓴다. 바꿀 설정은 없고 확인만 한다.

1. 작업 표시줄 Wi-Fi 아이콘에서 집 Wi-Fi가 **"자동으로 연결"** 인지 본다(대부분 이미 켜져 있다).
2. 공유기에 2.4GHz와 5GHz가 따로 있으면 5GHz에 연결한다. 연결 대역은 `netsh wlan show interfaces`의 "대역(Band)" 줄로 확인한다.
3. 무선 어댑터 절전은 바꾸지 않는다. 2026-12-11 확인 결과, 이 노트북(Intel Wi-Fi 6E AX211)은 장치 관리자에 전원 관리 탭이 없고, `Get-NetAdapterPowerManagement -Name "Wi-Fi"`에도 Windows가 어댑터를 끄는 항목이 없다. 전원 옵션에도 "무선 어댑터 설정"이 없다. 끊김 여부는 5절 핑 시험으로 판단한다.

## 2. 프로젝트 전용 전원 관리 옵션 만들기 (IC-07, 처음 한 번)

지금 전원 관리 옵션을 복사해 "laterbox 서버" 옵션을 만들고, **복사본에만** 서버용 값을 넣는다. 원래 옵션은 그대로 남는다.

**관리자 PowerShell**(시작 버튼 우클릭 → 터미널(관리자))에서 실행한다.

```powershell
# 1. 현재 활성 옵션(예: SAMSUNG MODE)의 GUID를 확인해 적어 둔다 (되돌릴 때 쓴다)
powercfg /getactivescheme

# 2. 현재 옵션을 복사하고, 새 옵션의 GUID를 변수에 담는다
$server = [regex]::Match((powercfg /duplicatescheme SCHEME_CURRENT), '[0-9a-fA-F-]{36}').Value
$server   # 화면에 나온 GUID를 적어 둔다

# 3. 이름을 붙인다
powercfg /changename $server "laterbox 서버"

# 4. 복사본에만 서버용 값을 넣는다 (전원 연결 시에만 적용, 배터리 값은 그대로)
powercfg /setacvalueindex $server SUB_SLEEP STANDBYIDLE 0      # 절전 안 함
powercfg /setacvalueindex $server SUB_SLEEP HIBERNATEIDLE 0    # 최대 절전 안 함
powercfg /setacvalueindex $server SUB_BUTTONS LIDACTION 0      # 덮개를 닫아도 아무 것도 안 함
# (LIDACTION 별칭이 오류를 내면 덮개 설정 GUID로: powercfg /setacvalueindex $server SUB_BUTTONS 5ca83367-6e45-459f-a27b-476b1d01c936 0)
powercfg /setacvalueindex $server SUB_VIDEO VIDEOIDLE 600      # 화면만 10분(600초) 뒤 끈다

# 5. 목록에 생겼는지 확인한다 ("laterbox 서버"가 보이면 된다. *는 지금 활성 옵션)
powercfg /list
```

- 적어 둘 것: 원래 옵션 GUID, "laterbox 서버" GUID. 비밀 값이 아니므로 메모장 등에 적어 둬도 된다.
- 이 명령들은 원래 옵션(SAMSUNG MODE)을 바꾸지 않는다. 새 옵션을 만들고 그 값만 바꾼다.

## 3. 서버로 켤 때와 끌 때

**켤 때**
1. 충전기를 꽂는다. 덮개를 연 채 거치대에 세운다(발열 때문에 덮개는 여는 것을 권장한다. 덮개를 닫아도 전용 옵션에서는 멈추지 않는다).
2. 전용 옵션으로 바꾼다.
   ```powershell
   powercfg /setactive <laterbox 서버 GUID>
   powercfg /getactivescheme   # "laterbox 서버"인지 확인
   ```
3. Docker Desktop을 켜고 서비스를 띄운다(명령은 `setup-081-laptop-deploy.md` 5절 2번).

**끌 때**
1. 서비스를 내린다(`setup-081-laptop-deploy.md` 9절. `--profile server`를 빼면 통로 컨테이너가 남는다). Docker Desktop은 필요 없으면 종료한다.
2. 원래 옵션으로 되돌린다.
   ```powershell
   powercfg /setactive <원래 옵션 GUID>
   powercfg /getactivescheme   # 원래 옵션(예: SAMSUNG MODE)인지 확인
   ```

> Samsung Settings나 Windows가 전원 관리 옵션을 스스로 바꾸는지는 확인하지 않았다(미확인). 켜 둔 뒤 `powercfg /getactivescheme`로 한 번 더 확인한다.

## 4. 재부팅과 로그인 (IC-04, IC-05)

- 자동 로그인은 쓰지 않는다. 설정은 바꾸지 않고 확인만 한다.
  - 가장 간단한 확인: 켤 때 PIN·지문·얼굴·암호 중 하나를 입력해야 바탕화면이 나오면 자동 로그인을 쓰지 않는 것이다.
  - `Win + R` → `netplwiz`에 "사용자 이름과 암호를 입력해야 이 컴퓨터를 사용할 수 있음" 체크 상자가 보이면 체크된 채로 둔다. **체크 상자가 보이지 않으면** "Windows Hello 로그인만 허용"(설정 → 계정 → 로그인 옵션)이 켜져 있어서다. 이 상태에서는 netplwiz로 자동 로그인을 켤 수 없으므로 그대로 둔다.
  - 명령으로 확인(읽기만 함): `Get-ItemProperty 'HKLM:\SOFTWARE\Microsoft\Windows NT\CurrentVersion\Winlogon' | Select-Object AutoAdminLogon` → `0`이거나 비어 있으면 꺼져 있다. 같은 위치에 암호가 저장되어 있을 수 있으므로 `Select-Object` 없이 전체를 출력하지 않는다.
  - 2026-12-11 확인: 켤 때 지문 또는 PIN 입력이 필요하다(netplwiz 체크 상자는 보이지 않음).
- Windows 업데이트 사용 시간은 바꾸지 않는다. 서버로 켜 둔 중에 업데이트로 재부팅되면 다시 로그인해 3절 "켤 때"를 반복한다(한계로 둔다).
- 전원 관리 옵션은 재부팅 후에도 마지막에 고른 것이 유지되는 것이 Windows 기본 동작이다. 재부팅 뒤 `powercfg /getactivescheme`로 확인한다.

## 5. 제대로 됐는지 확인 (완료 기준)

Windows는 기본으로 외부에서 오는 핑에 응답하지 않는다(방화벽). 그래서 **시험할 때만** 핑을 허용하는 규칙을 넣고, 끝나면 바로 지운다.

1. 3절 "켤 때" 1~2번을 한다(충전기 연결, 전용 옵션 활성).
2. 노트북의 Wi-Fi IP를 확인한다(예: `192.168.50.x`. 예시 주소가 아니라 실제로 나온 값을 쓴다).
   ```powershell
   Get-NetIPAddress -AddressFamily IPv4 -InterfaceAlias "Wi-Fi" | Select-Object IPAddress
   ```
3. 노트북 **관리자 PowerShell**에서 핑 허용 규칙을 넣는다.
   ```powershell
   New-NetFirewallRule -DisplayName "laterbox 핑 시험" -Direction Inbound -Protocol ICMPv4 -IcmpType 8 -Action Allow
   ```
4. **덮개를 닫는다.** 전용 옵션이 제대로 들어갔는지 보는 시험이다.
5. 같은 공유기에 연결된 **개발 PC**에서 핑을 보낸다.
   ```powershell
   ping <노트북 Wi-Fi IP>
   ```
   - 응답이 모두 오고 **손실(Lost)이 0**이면 통과다. Wi-Fi는 응답 시간(ms)이 가끔 튀는 것이 정상이다. 시간보다 손실을 본다.
   - 오래 켜 두어도 끊기지 않는지 보고 싶으면 `ping -n 1800 <IP>`(1초 간격 30분)로 길게 본다(선택).
   - "요청 시간이 만료되었습니다"가 이어지면 6절을 본다.
6. 덮개를 열고, 노트북 관리자 PowerShell에서 **규칙을 지운다.**
   ```powershell
   Remove-NetFirewallRule -DisplayName "laterbox 핑 시험"
   ```
7. 계속 서버로 쓰지 않을 거면 3절 "끌 때"로 원래 옵션으로 되돌린다.

> 2026-12-11 실제 결과: 덮개를 닫은 상태에서 3번 모두 응답(2~4ms, 손실 0)으로 통과했다. 처음에는 규칙 없이 시도해 시간 초과가 났고, 원인은 방화벽이었다.

## 6. 막혔을 때

| 증상 | 확인할 것 |
|---|---|
| `powercfg /duplicatescheme`가 오류를 낸다 | 관리자 PowerShell인지. 그래도 안 되면 오류 문구를 Claude에게 알린다 |
| `powercfg /list`에 "laterbox 서버"가 없다 | 2절 2~3번을 다시. `$server`가 비어 있으면 `powercfg /duplicatescheme SCHEME_CURRENT`를 그대로 실행해 나온 GUID를 직접 쓴다 |
| 덮개를 열어 둬도 핑이 처음부터 전혀 안 된다 | 5절 3번 규칙을 넣었는지(Windows 방화벽은 기본으로 핑에 응답하지 않는다). IP가 실제 노트북 주소인지(2번). 개발 PC에서 `arp -a`에 노트북 IP가 보이면 연결은 된 것이고 방화벽이 막는 것이다 |
| 덮개를 닫으면 핑이 끊긴다 | 충전기 연결 여부(서버용 값은 전원 연결 시에만 적용), `powercfg /getactivescheme` |
| 가끔 몇 초씩 끊긴다 | 공유기와의 거리·벽, 5GHz↔2.4GHz 바꿔 보기. 계속되면 유선 LAN 어댑터 검토(IC-06) |

## 7. 프로젝트가 끝나면 (되돌리기)

```powershell
powercfg /setactive <원래 옵션 GUID>      # 1. 원래 옵션으로 (활성 옵션은 지울 수 없다)
powercfg /delete <laterbox 서버 GUID>     # 2. 전용 옵션 삭제
powercfg /list                            # 3. 목록에서 사라졌는지 확인
```

배터리 보호(Samsung Settings)를 켰다면 원하는 대로 두거나 끈다.

## 8. 선택: 배터리 보호

충전기를 오래 꽂아 둘 때 배터리 수명을 지키는 기능이다. 평소에도 도움이 되므로 켜 둬도 되지만, 이 프로젝트의 필수 항목은 아니다.

- Samsung Settings → 배터리 및 성능 → 배터리 보호. 켜면 최대 충전이 제한된다(삼성 안내 기준 85%, 지역·버전에 따라 다르다).
- 2026-12-11: 이 노트북은 80%로 켜 두었다(Samsung Settings 화면에서 고른 값).

## 9. 기록할 것 (DEVLOG)

결과를 Claude에게 알려 주면 DEVLOG에 정리한다.

- Wi-Fi: 대역(5GHz/2.4GHz), 어댑터(AX211), 절전 항목 없음 확인
- 전용 옵션: 만든 날짜, 서버용 값 4개(절전·최대 절전 안 함, 덮개 동작 없음, 화면 10분), 원래 옵션 이름
- 핑 확인: 보낸 수·받은 수·손실 수, 응답 시간, 덮개 닫은 상태였는지, 시험 뒤 방화벽 규칙을 지웠는지
- 자동 로그인 미사용 확인, 배터리 보호 사용 여부
- **적지 않는 것**: Windows 계정 비밀번호·PIN, Wi-Fi 비밀번호

## 출처

- `powercfg` 명령(`/duplicatescheme`, `/changename`, `/setacvalueindex`, `/setactive`, `/delete`, `/list`, `/getactivescheme`)과 별칭(`SUB_SLEEP STANDBYIDLE`, `SUB_SLEEP HIBERNATEIDLE`, `SUB_BUTTONS LIDACTION`, `SUB_VIDEO VIDEOIDLE`)은 Windows 기본 명령이다. 2026-12-11 개발 PC(데스크톱)의 `powercfg /aliases`로 `SUB_SLEEP`·`STANDBYIDLE`·`HIBERNATEIDLE`·`SUB_BUTTONS`·`SUB_VIDEO`·`VIDEOIDLE`가 있음을 확인했다. `LIDACTION`은 데스크톱에서는 확인하지 못했고, 2026-12-11 노트북에서 2절 명령이 오류 없이 실행되고 덮개를 닫은 상태에서 핑이 응답해 동작을 확인했다. `SCHEME_CURRENT`는 별칭 목록에는 없지만 `powercfg /query SCHEME_CURRENT …`와 노트북의 2절 실행으로 동작을 확인했다.
- `New-NetFirewallRule`·`Remove-NetFirewallRule`(Windows 기본 NetSecurity 모듈): 2026-12-11 노트북에서 실행해 규칙 추가 후 핑 응답, 삭제를 확인했다.
- Samsung Galaxy Book 배터리 보호: https://www.samsung.com/za/support/galaxy-battery/galaxy-book-battery/ , 85% 제한 안내: https://www.samsung.com/us/support/troubleshoot/TSG10001493/
