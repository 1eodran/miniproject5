#!/bin/bash
# CodeDeploy가 이미 이 서버를 ALB에서 뺀 뒤 실행됨. 첫 배포에는 서비스가 없으므로 실패해도 넘어감
systemctl stop re-view || true
