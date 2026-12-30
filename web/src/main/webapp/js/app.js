/* 中国象棋 Web 主线程控制器：桥接 GameSession、Canvas 渲染、Worker AI 与界面交互 */
(function () {
  'use strict';

  var WIDTH = XiangqiBoard.WIDTH;
  var HEIGHT = XiangqiBoard.HEIGHT;

  var canvas = document.getElementById('board');
  var renderer = new XiangqiBoard.BoardRenderer(canvas);
  var statusEl = document.getElementById('status');
  var overlay = document.getElementById('overlay');
  var overlayMessage = document.getElementById('overlay-message');
  var difficultySelect = document.getElementById('difficulty');
  var undoBtn = document.getElementById('undo');
  var resignBtn = document.getElementById('resign');
  var drawBtn = document.getElementById('draw');
  var soundBtn = document.getElementById('sound-toggle');
  var newGameBtn = document.getElementById('new-game');
  var playAgainBtn = document.getElementById('play-again');

  var state = null;
  var worker = null;
  var workerBusy = false;
  var pendingRequestId = 0;

  var prevLastMoveKey = null;
  var prevGameOver = '';
  var prevInCheck = false;
  var prevPieceCount = null;

  var difficultyIndex = loadNumber('xiangqi.difficulty', 1);
  if (difficultyIndex < 0 || difficultyIndex > 2) difficultyIndex = 1;
  var soundOn = loadString('xiangqi.sound', 'on') !== 'off';

  // === 设置持久化 ===

  function loadString(key, fallback) {
    try {
      var v = localStorage.getItem(key);
      return v === null ? fallback : v;
    } catch (e) {
      return fallback;
    }
  }

  function loadNumber(key, fallback) {
    var raw = loadString(key, '');
    if (raw === '') return fallback;
    var n = parseInt(raw, 10);
    return isNaN(n) ? fallback : n;
  }

  function saveString(key, value) {
    try {
      localStorage.setItem(key, value);
    } catch (e) {
      // 忽略隐私模式下的存储异常
    }
  }

  function parse(json) {
    try {
      return JSON.parse(json);
    } catch (e) {
      console.error('状态 JSON 解析失败', e, json);
      return state;
    }
  }

  // === Web Worker 管理 ===

  function createWorker() {
    worker = new Worker('js/ai-worker.js');
    worker.onmessage = onWorkerMessage;
    worker.onerror = function (e) {
      console.error('AI Worker 错误', e);
      workerBusy = false;
      pendingRequestId = 0;
    };
  }

  function resetWorker() {
    if (worker) worker.terminate();
    workerBusy = false;
    pendingRequestId = 0;
    createWorker();
  }

  function onWorkerMessage(e) {
    var data = e.data || {};
    if (data.type !== 'aiResult') return;
    if (data.requestId !== pendingRequestId) return; // 过期结果
    workerBusy = false;
    pendingRequestId = 0;
    if (!state || state.state !== 'AI_THINKING') return;

    var json;
    if (data.move) {
      json = chessApplyAiResult(data.requestId,
        data.move.fromRow, data.move.fromCol, data.move.toRow, data.move.toCol);
    } else {
      json = chessApplyAiResult(data.requestId, -1, -1, -1, -1);
    }
    render(parse(json));
  }

  function maybeDispatchAi() {
    if (!state || state.state !== 'AI_THINKING' || workerBusy) return;
    var raw = chessPendingAiRequest();
    if (!raw) return;
    var req;
    try {
      req = JSON.parse(raw);
    } catch (e) {
      return;
    }
    pendingRequestId = req.requestId;
    workerBusy = true;
    worker.postMessage({
      type: 'ai',
      requestId: req.requestId,
      fen: req.fen,
      color: req.color,
      difficulty: req.difficulty
    });
  }

  // === 音效（WebAudio 合成） ===

  var audioCtx = null;

  function ensureAudio() {
    if (!audioCtx) {
      var AC = window.AudioContext || window.webkitAudioContext;
      if (AC) audioCtx = new AC();
    }
    if (audioCtx && audioCtx.state === 'suspended') {
      audioCtx.resume();
    }
    return audioCtx;
  }

  function tone(freq, start, duration, type, volume) {
    var ctx = ensureAudio();
    if (!ctx) return;
    var t0 = ctx.currentTime + start;
    var osc = ctx.createOscillator();
    var gain = ctx.createGain();
    osc.type = type || 'sine';
    osc.frequency.setValueAtTime(freq, t0);
    gain.gain.setValueAtTime(0.0001, t0);
    gain.gain.exponentialRampToValueAtTime(volume || 0.16, t0 + 0.01);
    gain.gain.exponentialRampToValueAtTime(0.0001, t0 + duration);
    osc.connect(gain);
    gain.connect(ctx.destination);
    osc.start(t0);
    osc.stop(t0 + duration + 0.02);
  }

  function playSound(kind) {
    if (!soundOn) return;
    switch (kind) {
      case 'move':
        tone(520, 0, 0.08, 'triangle', 0.16);
        break;
      case 'capture':
        tone(220, 0, 0.12, 'square', 0.13);
        tone(160, 0.06, 0.14, 'sawtooth', 0.1);
        break;
      case 'check':
        tone(880, 0, 0.1, 'triangle', 0.15);
        tone(1100, 0.11, 0.14, 'triangle', 0.15);
        break;
      case 'win':
        tone(523, 0, 0.14, 'triangle', 0.17);
        tone(659, 0.14, 0.14, 'triangle', 0.17);
        tone(784, 0.28, 0.24, 'triangle', 0.17);
        break;
      case 'lose':
        tone(392, 0, 0.16, 'sine', 0.15);
        tone(330, 0.16, 0.16, 'sine', 0.15);
        tone(262, 0.32, 0.28, 'sine', 0.15);
        break;
      default:
        tone(440, 0, 0.16, 'sine', 0.13);
        tone(440, 0.18, 0.22, 'sine', 0.11);
        break;
    }
  }

  function playStateSounds(s) {
    var lastKey = s.lastMove
      ? [s.lastMove.fromRow, s.lastMove.fromCol, s.lastMove.toRow, s.lastMove.toCol].join(',')
      : '';
    var gameOverChanged = !!s.gameOver && s.gameOver !== prevGameOver;

    if (gameOverChanged) {
      if (s.gameOver.indexOf('你赢了') >= 0) {
        playSound('win');
      } else if (s.gameOver.indexOf('认输') >= 0) {
        playSound('lose');
      } else {
        playSound('draw');
      }
    } else if (lastKey && lastKey !== prevLastMoveKey) {
      var pieceCount = s.pieces ? s.pieces.length : 0;
      if (prevPieceCount !== null && pieceCount < prevPieceCount) {
        playSound('capture');
      } else {
        playSound('move');
      }
      if (s.inCheck && !prevInCheck) {
        setTimeout(function () { playSound('check'); }, 120);
      }
    } else if (s.inCheck && !prevInCheck) {
      playSound('check');
    }

    prevLastMoveKey = lastKey;
    prevGameOver = s.gameOver || '';
    prevInCheck = !!s.inCheck;
    prevPieceCount = s.pieces ? s.pieces.length : 0;
  }

  // === 渲染 ===

  function render(newState) {
    if (!newState) return;
    state = newState;
    renderer.render(state);

    var statusText = state.status || '';
    if (state.inCheck && state.state !== 'GAME_OVER') {
      statusText += ' · 将军！';
    }
    statusEl.textContent = statusText;

    var playerTurn = state.state === 'PLAYER_TURN';
    undoBtn.disabled = !state.canUndo;
    resignBtn.disabled = !playerTurn;
    drawBtn.disabled = !playerTurn;

    if (state.state === 'GAME_OVER' && state.gameOver) {
      overlayMessage.textContent = state.gameOver;
      overlay.classList.remove('hidden');
    } else {
      overlay.classList.add('hidden');
    }

    playStateSounds(state);
    maybeDispatchAi();
  }

  // === 交互 ===

  function handleCellClick(clientX, clientY) {
    if (!state) return;
    var rect = canvas.getBoundingClientRect();
    if (rect.width === 0 || rect.height === 0) return;
    var x = (clientX - rect.left) * WIDTH / rect.width;
    var y = (clientY - rect.top) * HEIGHT / rect.height;
    var col = renderer.toCol(x);
    var row = renderer.toRow(y);
    if (row < 0 || row >= 10 || col < 0 || col >= 9) return;
    render(parse(chessClickCell(row, col)));
  }

  function startNewGame(diffIdx) {
    resetWorker();
    prevLastMoveKey = null;
    prevGameOver = '';
    prevInCheck = false;
    prevPieceCount = null;
    render(parse(chessRestart(diffIdx)));
  }

  function updateSoundButton() {
    soundBtn.textContent = soundOn ? '音效: 开' : '音效: 关';
  }

  canvas.addEventListener('click', function (e) {
    handleCellClick(e.clientX, e.clientY);
  });

  newGameBtn.addEventListener('click', function () {
    startNewGame(difficultyIndex);
  });

  playAgainBtn.addEventListener('click', function () {
    startNewGame(difficultyIndex);
  });

  difficultySelect.addEventListener('change', function () {
    var v = parseInt(difficultySelect.value, 10);
    difficultyIndex = isNaN(v) ? 1 : v;
    saveString('xiangqi.difficulty', String(difficultyIndex));
    startNewGame(difficultyIndex);
  });

  undoBtn.addEventListener('click', function () {
    if (!state || !state.canUndo) return;
    render(parse(chessUndo()));
  });

  resignBtn.addEventListener('click', function () {
    if (!state || state.state !== 'PLAYER_TURN') return;
    if (!window.confirm('确定认输吗？')) return;
    render(parse(chessResign()));
  });

  drawBtn.addEventListener('click', function () {
    if (!state || state.state !== 'PLAYER_TURN') return;
    if (!window.confirm('确定和棋吗？')) return;
    render(parse(chessAgreeDraw()));
  });

  soundBtn.addEventListener('click', function () {
    soundOn = !soundOn;
    saveString('xiangqi.sound', soundOn ? 'on' : 'off');
    updateSoundButton();
    if (soundOn) playSound('move');
  });

  // === 初始化 ===

  difficultySelect.value = String(difficultyIndex);
  updateSoundButton();

  if ('serviceWorker' in navigator) {
    window.addEventListener('load', function () {
      navigator.serviceWorker.register('sw.js').catch(function (err) {
        console.warn('Service Worker 注册失败', err);
      });
    });
  }

  startNewGame(difficultyIndex);
})();
