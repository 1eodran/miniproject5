// CloudFront Function (viewer request, 기본 behavior = S3에만 연결)
// 확장자 없는 경로(/library 등)는 React가 처리하도록 index.html을 돌려줌.
// 배포 전체에 걸리는 "사용자 정의 오류 응답"을 쓰면 /api/* 의 404 JSON까지 index.html로 바뀌므로 쓰지 않음
function handler(event) {
  var request = event.request;
  if (request.uri.indexOf('.') === -1) {
    request.uri = '/index.html';
  }
  return request;
}
