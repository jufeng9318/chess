/* Web Worker：加载 TeaVM 编译的 core.js，负责 AI 搜索与棋谱分析 */
importScripts('gen/core.js');

self.onmessage = function (e) {
  var msg = e.data;
  if (!msg) return;

  if (msg.type === 'ai') {
    var move = null;
    try {
      var colorIndex = msg.color === 'RED' ? 0 : 1;
      var res = chessFindBestMove(msg.fen, colorIndex, msg.difficulty);
      var parsed = JSON.parse(res || '{}');
      if (typeof parsed.fromRow === 'number') move = parsed;
    } catch (err) {
      move = null;
    }
    self.postMessage({ type: 'aiResult', requestId: msg.requestId, move: move });
  } else if (msg.type === 'analyzePly') {
    var analysis = null;
    try {
      var raw = chessAnalyzePly(msg.recordJson, msg.plyIndex);
      var p = JSON.parse(raw || '{}');
      if (typeof p.ply === 'number') analysis = p;
    } catch (err) {
      analysis = null;
    }
    self.postMessage({ type: 'analysisPly', requestId: msg.requestId, analysis: analysis });
  }
};
