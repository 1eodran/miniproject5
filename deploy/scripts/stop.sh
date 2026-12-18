#!/bin/bash
# 첫 배포에는 서비스가 없으므로 실패해도 넘어감
systemctl stop re-view || true
