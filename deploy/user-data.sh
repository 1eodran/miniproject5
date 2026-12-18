#!/bin/bash
# Launch Template User data (Amazon Linux 2023): 서버가 처음 뜰 때 1회 설치.
# 앱(JAR·React·nginx 설정)은 CodeDeploy가 ASG의 마지막 성공 버전을 자동으로 배포함
set -euxo pipefail
dnf install -y java-17-amazon-corretto-headless nginx amazon-cloudwatch-agent ruby

TOKEN=$(curl -sfX PUT http://169.254.169.254/latest/api/token -H "X-aws-ec2-metadata-token-ttl-seconds: 60")
REGION=$(curl -sf -H "X-aws-ec2-metadata-token: $TOKEN" http://169.254.169.254/latest/meta-data/placement/region)

curl -fsSL -o /tmp/codedeploy-install "https://aws-codedeploy-$REGION.s3.$REGION.amazonaws.com/latest/install"
chmod +x /tmp/codedeploy-install
/tmp/codedeploy-install auto
