# AWS 배포 (최종안: CloudFront + ALB + Auto Scaling + 수동 승인 파이프라인)

리전은 Supabase와 같은 **ap-northeast-2 (서울)** 입니다. 도메인 없이 CloudFront 기본 주소(`https://xxxx.cloudfront.net`)로 HTTPS를 씁니다.

```
코드 배포
GitHub miniproject5(main) ─┐
GitHub miniproject4(miniproject5) ─┴► CodePipeline ─► CodeBuild ─► 운영자 승인 ─► CodeDeploy
                                       (S3 아티팩트)   테스트·JAR·React   SNS 📧      ASG 한 대씩

사용자 요청                                        VPC 10.0.0.0/16
사용자 ─HTTPS─► CloudFront ─HTTP─► IGW ─► ALB :80 ─► 대상 그룹 :80 (헬스체크 /actuator/health/liveness)
                                                     ├─ Public Subnet A 10.0.1.0/24 (2a): EC2 ─ nginx :80 ─ React
                                                     └─ Public Subnet C 10.0.2.0/24 (2c): EC2    └ /api/v1 → Spring :8080
                                                        (Auto Scaling Group: 최소 2, 최대 4, CPU 50%)
EC2 ─► Supabase(PostgreSQL·Storage), OpenAI ─ 외부 (IGW 경유)
Spring ─► SNS re-view-events ─► 📧 운영자 (회원가입·완독)

모니터링
ALB·ASG·EC2 지표, nginx·Spring 로그 ─► CloudWatch ─경보─► SNS re-view-alarms ─► 📧 팀
CodePipeline 실패 ─────────────────────────────────────────► SNS re-view-alarms
```

nginx가 화면 요청에는 React 파일을, `/api/v1/`과 `/actuator/health` 요청은 같은 서버의 Spring으로 넘깁니다. 화면과 API가 같은 주소라서 프론트는 `/api/v1` 상대경로로 빌드합니다.

## 이 폴더의 파일

| 파일 | 쓰는 곳 |
|---|---|
| `../buildspec.yml` | CodeBuild: 백엔드 테스트·JAR + 프론트 빌드 → CodeDeploy 묶음 하나 |
| `../appspec.yml` | CodeDeploy: 중지 → 복사 → 시작 → 헬스체크 (ALB 해제·등록은 CodeDeploy가 자동으로) |
| `nginx/re-view.conf` | nginx: React 제공, API·헬스체크 프록시, 업로드 10MB, 대기 180초 |
| `re-view.service` | systemd: Spring을 `127.0.0.1:8080`에서 실행, 로그 파일 `/var/log/re-view/app.log` |
| `scripts/start.sh` | SSM `/team13/env` → `/etc/re-view.env`, Spring·nginx·CloudWatch Agent (재)시작 |
| `scripts/validate.sh` | nginx를 거쳐 `/actuator/health`(DB 포함)와 React `index.html` 확인 |
| `cloudwatch-agent.json` | 로그 3개(`/re-view/app`, `nginx-access`, `nginx-error`) + 메모리·디스크 지표 |
| `user-data.sh` | Launch Template: Java 17, nginx, CloudWatch Agent, CodeDeploy Agent 설치 |

## 설정 순서

### 1. SSM Parameter Store: 파라미터 하나 `/team13/env`

이름 `/team13/env`, 계층 **표준**, 유형 **보안 문자열**(KMS 키 `alias/aws/ssm`), 값에는 백엔드 `.env`와 같은 형식(`이름=값` 한 줄씩)으로 아래 항목을 붙여 넣습니다. 값 하나를 바꿀 때도 이 파라미터 전체를 편집하고, 표준 계층이라 4KB까지 들어갑니다. 바꾼 값은 다음 배포(또는 `start.sh` 재실행) 때 서버에 반영됩니다.

| 이름 | 값 |
|---|---|
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | 서울 Supabase session pooler (5432) |
| `JWT_SECRET` | 모든 서버가 같은 값 (`openssl rand -base64 32`) |
| `SUPABASE_URL`, `SUPABASE_SECRET_KEY`, `SUPABASE_STORAGE_BUCKET` | Storage |
| `OPENAI_API_KEY` | AI 표지 생성 |
| `SNS_TOPIC_ARN` | 3번의 `re-view-events` ARN |
| `CORS_ALLOWED_ORIGINS` | 7번에서 만든 `https://xxxx.cloudfront.net` (**없으면 로그인 등 POST가 403**) |

### 2. IAM Role

| Role | 권한 |
|---|---|
| EC2 (`re-view-ec2`, Launch Template에 지정) | `AmazonSSMManagedInstanceCore`, `CloudWatchAgentServerPolicy`, `ssm:GetParameter` (`parameter/team13/env`), `sns:Publish` (`re-view-events`만), `s3:GetObject` (파이프라인 아티팩트 버킷) |
| CodeDeploy | `AWSCodeDeployRole` |
| CodeBuild | 콘솔 기본 Role + `ssm:GetParameters` (`parameter/team13/env`) |
| CodePipeline | 콘솔 기본 Role + `sns:Publish` (`re-view-approval`) |

### 3. SNS 토픽 3개와 이메일 구독

| 토픽 | 발행하는 곳 | 구독 |
|---|---|---|
| `re-view-approval` | CodePipeline 운영자 승인 단계 | 승인자 |
| `re-view-alarms` | CloudWatch 경보, 파이프라인 알림 규칙 | 팀 |
| `re-view-events` | Spring (`SnsNotifier`) | 운영자 `{"eventType": ["MEMBER_SIGNED_UP"]}`, 팀 `{"eventType": ["BOOK_COMPLETED"]}` |

메일로 온 **Confirm subscription**을 눌러야 받기 시작합니다.

### 4. 네트워크와 보안 그룹
- VPC `10.0.0.0/16`, 퍼블릭 서브넷 `10.0.1.0/24`(2a), `10.0.2.0/24`(2c), IGW, 라우팅 `0.0.0.0/0 → IGW`
- `alb-sg`: 인바운드 80 ← CloudFront 관리형 prefix list `com.amazonaws.global.cloudfront.origin-facing` (ALB 주소로 직접 들어오는 HTTP 차단)
- `ec2-sg`: 인바운드 80 ← `alb-sg`만. 22, 8080은 열지 않음 (접속은 Session Manager)

### 5. ALB, 대상 그룹, Launch Template, Auto Scaling
- 대상 그룹: HTTP 80, 헬스체크 **`/actuator/health/liveness`** 200, 간격 15초, 정상 2회·비정상 3회, deregistration delay 30초
  - liveness는 DB를 보지 않습니다. Supabase 장애 때 ASG가 멀쩡한 서버를 계속 갈아 끼우지 않게 하기 위해서입니다. DB까지 보는 `/actuator/health`는 배포 검증(`validate.sh`)에서 씁니다.
- ALB: internet-facing, 서브넷 2a·2c, `alb-sg`, 리스너 HTTP 80 → 대상 그룹, **idle timeout 180초** (AI 표지 생성)
- Launch Template: Amazon Linux 2023, t3.small, `ec2-sg`, IAM Role `re-view-ec2`, User data = `user-data.sh`
- Auto Scaling Group: 서브넷 2a·2c, 대상 그룹 연결, **최소 2 · 원하는 2 · 최대 4**, 대상 추적 평균 CPU **50%**, 헬스체크 유형 **ELB**, 유예 기간 300초

### 6. CodeDeploy
애플리케이션 `re-view` (EC2/온프레미스) → 배포 그룹: **Auto Scaling 그룹** 선택, In-place, **`CodeDeployDefault.OneAtATime`**, 로드 밸런서 사용(위 대상 그룹), 실패하면 롤백

ASG가 새 서버를 띄우면 CodeDeploy가 마지막으로 성공한 버전을 자동으로 설치합니다.

### 7. CloudFront
- 오리진: ALB DNS 이름, **HTTP only**, 포트 80, Response timeout 60초
- 기본 Behavior: **Redirect HTTP to HTTPS**, 모든 HTTP 메서드, 캐시 정책 `CachingDisabled`, 오리진 요청 정책 `AllViewerExceptHostHeader`
- (선택) Behavior `/assets/*`: 캐시 정책 `CachingOptimized` (해시가 붙은 빌드 파일이라 캐시해도 안전)
- 만든 뒤 배포 주소를 1번의 `CORS_ALLOWED_ORIGINS`에 넣습니다.

### 8. CodePipeline (V2)
1. Source: GitHub (CodeConnections) 액션 2개 (괄호 안은 **출력 아티팩트 이름**)
   - 백엔드: `aivlestudy/miniproject5`, `main` (`BackendSource`, 생성 마법사가 만든 `SourceArtifact` 그대로여도 됨)
   - 프론트: `aivlestudy/miniproject4`, `miniproject5` (**정확히 `FrontendSource`**: CodeBuild는 두 번째 소스 경로를 출력 아티팩트 이름으로 `$CODEBUILD_SRC_DIR_FrontendSource`에 넣고, `buildspec.yml`이 이 변수를 씀. 액션 이름은 상관없음)
2. Build: CodeBuild (Amazon Linux 표준 이미지 5.0), 입력 아티팩트 두 개, **Primary source는 백엔드 아티팩트**
3. **운영자 승인**: Manual approval, SNS `re-view-approval`
4. Deploy: CodeDeploy `re-view`

알림 규칙: 파이프라인 "실패" → `re-view-alarms`. 어느 저장소에 push해도 파이프라인이 실행됩니다.

### 9. CloudWatch 경보 → `re-view-alarms`
로그 그룹 `/re-view/app`, `/re-view/nginx-access`, `/re-view/nginx-error`는 Agent가 만들고, 보존 기간(예: 14일)은 콘솔에서 설정합니다.

| 경보 | 조건 |
|---|---|
| ALB `HTTPCode_Target_5XX_Count` | 5분 합계 > 5 |
| ALB `UnHealthyHostCount` | ≥ 1 (5분) |
| ALB `TargetResponseTime` p95 | > 1초 (5분) |
| ASG 평균 `CPUUtilization` | > 80% (10분, 최대 4대까지 늘린 뒤에도 과부하) |
| CWAgent `mem_used_percent` (ASG) | > 85% (10분) |
| `/re-view/app` 지표 필터 `ERROR` | 5분 합계 > 10 |

## 확인
- [ ] `https://xxxx.cloudfront.net` 접속, 로그인, 책 꽂기, 새로고침한 화면 경로, 없는 API 경로가 JSON 404
- [ ] `http://` 접속이 `https://`로 바뀌고, ALB 주소로 직접 접속하면 막힘
- [ ] push → 승인 메일 → 승인하면 한 대씩 배포, 거절하면 기존 버전 유지
- [ ] 헬스체크가 실패하는 버전은 첫 서버에서 멈추고 롤백, `re-view-alarms` 메일
- [ ] 서버 한 대를 종료해도 서비스가 이어지고 ASG가 새 서버를 채움 (새 서버에도 자동 배포)
- [ ] 회원가입·완독 메일, AI 표지 생성(`low` 품질)

## 알려진 제한
- **AI 표지 시간**: Spring·nginx·ALB는 180초까지 기다리지만 CloudFront는 60초입니다. `high` 품질이 60초를 넘으면 504이므로 Service Quotas에서 오리진 응답 제한 시간을 최대 180초로 상향 요청합니다.
- **CloudFront → ALB 구간은 HTTP**입니다 (도메인이 없어 ALB에 인증서를 붙일 수 없음). 도메인을 연결하면 ACM 인증서로 이 구간도 HTTPS로 바꿉니다.
- **DB 연결 수**: 서버 최대 4대 × Hikari 3 = 12개이고, Supabase session pooler 한도는 15개입니다. 팀원 로컬 실행까지 같은 DB를 쓰면 넘칠 수 있습니다.
- CodeBuild 테스트는 운영과 같은 Supabase DB에 연결합니다.
