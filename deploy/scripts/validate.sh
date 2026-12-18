#!/bin/bash
# 새 버전이 뜰 때까지 최대 2분 대기 (Flyway 검증 포함 기동 약 20초). 실패하면 CodeDeploy가 배포 실패 처리
for _ in $(seq 1 60); do
  curl -sf http://localhost:8080/actuator/health > /dev/null && exit 0
  sleep 2
done
journalctl -u re-view -n 50 --no-pager
exit 1
