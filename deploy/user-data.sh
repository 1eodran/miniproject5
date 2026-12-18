#!/bin/bash
# EC2 최초 1회 (Amazon Linux 2023): Java 17 + CodeDeploy Agent 설치
# EC2를 만들 때 IAM Role을 먼저 붙여야 Agent가 자격증명을 얻음
set -euxo pipefail
dnf install -y java-17-amazon-corretto-headless ruby

TOKEN=$(curl -sfX PUT http://169.254.169.254/latest/api/token -H "X-aws-ec2-metadata-token-ttl-seconds: 60")
REGION=$(curl -sf -H "X-aws-ec2-metadata-token: $TOKEN" http://169.254.169.254/latest/meta-data/placement/region)

curl -fsSL -o /tmp/codedeploy-install "https://aws-codedeploy-$REGION.s3.$REGION.amazonaws.com/latest/install"
chmod +x /tmp/codedeploy-install
/tmp/codedeploy-install auto
