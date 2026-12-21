# 백업 이미지. DB와 같은 postgres 이미지에 age만 더한다(PRD 7.1, IC-12, Task 085).
# pg_dump 버전이 DB 서버와 같아지고, db와 같은 이미지 층을 함께 써서 따로 받을 것이 거의 없다.
# 실행: docker compose -f infra/docker-compose.yml run --rm -T backup  (up으로는 뜨지 않는다. profile "backup")

# 1. age 공식 배포본을 받아 지문(SHA-256)을 확인한다. 다르면 빌드가 멈춘다.
#    지문은 2026-12-22 개발 PC에서 공식 서명 증명(.proof)을 sigsum-verify로 확인한 파일의 값이다(docs/TECH.md 3절).
#    Debian 기본 age(1.2.1)는 양자 내성 공개키(age1pq1…)를 읽지 못해 쓰지 않는다
FROM postgres:18.7 AS age
ADD --checksum=sha256:63d2f666efd5456eff86c956449ecb322f2b6eb6c5a5af4714ebb318650867cd \
    https://github.com/FiloSottile/age/releases/download/v1.4.0/age-v1.4.0-linux-amd64.tar.gz /tmp/age.tar.gz
RUN tar -xzf /tmp/age.tar.gz -C /tmp age/age

# 2. 최종 이미지: age 실행 파일 하나와 백업 스크립트만 넣는다(받은 압축 파일은 앞 단계에만 남는다)
FROM postgres:18.7
COPY --from=age /tmp/age/age /usr/local/bin/age
COPY --chmod=0755 backup.sh /usr/local/bin/backup.sh
# postgres 이미지의 일반 사용자로 실행한다(루트 불필요)
USER postgres
# exec 형식이라 sh를 거치지 않고 스크립트 첫 줄의 bash로 바로 돈다(sh로 돌면 pipefail이 없다)
ENTRYPOINT ["/usr/local/bin/backup.sh"]
