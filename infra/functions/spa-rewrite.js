// 画面の URL（/posts/1、/users/hanako など）を直接開いても SPA の index.html を返す。
// ビルドで作られるファイルだけはそのまま返す（frontend/public/ にファイルを足したらここにも足す）
function handler(event) {
  var request = event.request;
  if (!request.uri.startsWith('/assets/') && request.uri !== '/favicon.svg') {
    request.uri = '/index.html';
  }
  return request;
}
