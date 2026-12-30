/* Web Worker：加载 TeaVM 编译的 core.js 并在后台线程计算 AI 着法 */
importScripts('gen/core.js');

self.onmessage = function (e) {
  var msg = e.data;
  if (!msg || msg.type !== 'ai') return;

  var move = null;
  try {
    var colorIndex = msg.color === 'RED' ? 0 : 1;
    var res = chessFindBestMove(msg.fen, colorIndex, msg.difficulty);
    var parsed = JSON.parse(res || '{}');
    if (typeof parsed.fromRow === 'number') {
      move = parsed;
    }
  } catch (err) {
    move = null;
  }

  self.postMessage({
    type: 'aiResult',
    requestId: msg.requestId,
    move: move
  });
};
