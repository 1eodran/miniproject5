#!/bin/bash
# nginx를 거쳐 Spring(DB 포함)이 정상일 때까지 최대 2분 대기, 화면 파일도 확인.
# 실패하면 CodeDeploy가 배포를 멈추고 이 서버를 ALB에 다시 넣지 않음 (이전 버전으로 롤백)
for _ in $(seq 1 60); do
  if curl -sf http://localhost/actuator/health > /dev/null; then
    curl -sf http://localhost/ | grep -q '<div id="root">' && exit 0
    echo "React index.html이 없습니다" >&2
    exit 1
  fi
  sleep 2
done
journalctl -u re-view -n 50 --no-pager
exit 1
