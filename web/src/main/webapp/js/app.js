/* 中国象棋 Web 主线程控制器：对局、复盘、棋谱、FEN、分析、Worker AI */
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
  var viewRecordBtn = document.getElementById('view-record');

  var saveRecordBtn = document.getElementById('save-record');
  var openRecordBtn = document.getElementById('open-record');
  var recordFileInput = document.getElementById('record-file');
  var importFenBtn = document.getElementById('import-fen');
  var exportFenBtn = document.getElementById('export-fen');

  var moveListEl = document.getElementById('move-list');
  var reviewInfoEl = document.getElementById('review-info');
  var exitReviewBtn = document.getElementById('exit-review');
  var navFirstBtn = document.getElementById('nav-first');
  var navPrevBtn = document.getElementById('nav-prev');
  var navNextBtn = document.getElementById('nav-next');
  var navLastBtn = document.getElementById('nav-last');
  var analyzeBtn = document.getElementById('analyze-btn');
  var cancelAnalysisBtn = document.getElementById('cancel-analysis');
  var analysisProgressEl = document.getElementById('analysis-progress');
  var evalFillEl = document.getElementById('eval-fill');
  var evalLabelEl = document.getElementById('eval-label');

  var puzzleModeBtn = document.getElementById('puzzle-mode-btn');
  var puzzleBar = document.getElementById('puzzle-bar');
  var puzzlePanel = document.getElementById('puzzle-panel');
  var puzzleListEl = document.getElementById('puzzle-list');
  var puzzleTitleEl = document.getElementById('puzzle-title');
  var puzzleMovesEl = document.getElementById('puzzle-moves');
  var puzzleHintBtn = document.getElementById('puzzle-hint');
  var puzzleRestartBtn = document.getElementById('puzzle-restart');
  var puzzleBackBtn = document.getElementById('puzzle-back');
  var puzzleHintTextEl = document.getElementById('puzzle-hint-text');
  var puzzleSummaryEl = document.getElementById('puzzle-progress-summary');
  var toolbarRows = document.querySelectorAll('.toolbar-row');

  var state = null;
  var worker = null;
  var workerBusy = false;
  var pendingRequestId = 0;

  var reviewing = false;
  var reviewRecordJson = null;
  var reviewPly = 0;
  var reviewState = null;
  var overlayDismissed = false;

  var analysisMap = {};
  var analysisRunning = false;
  var analysisRequestId = 0;
  var analysisRecordJson = null;
  var analysisNext = 0;
  var analysisTotal = 0;

  var prevLastMoveKey = null;
  var prevGameOver = '';
  var prevInCheck = false;
  var prevPieceCount = null;

  // === 残局闯关 ===
  var puzzleMode = false;
  var puzzles = [];
  var puzzleLibraryLoaded = false;
  var currentPuzzle = null;
  var currentHint = null;
  var puzzleProgress = loadPuzzleProgress();
  var puzzleResultShown = '';
  var puzzleOverlayMessage = '';

  var difficultyIndex = loadNumber('xiangqi.difficulty', 1);
  if (difficultyIndex < 0 || difficultyIndex > 2) difficultyIndex = 1;
  var soundOn = loadString('xiangqi.sound', 'on') !== 'off';

  // === 存储与工具 ===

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
      console.error('JSON 解析失败', e, json);
      return null;
    }
  }

  function escapeHtml(s) {
    return String(s == null ? '' : s)
      .replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;');
  }

  function saveRecentLocal() {
    try {
      localStorage.setItem('xiangqi.recent', chessExportRecord());
    } catch (e) {
      // ignore
    }
  }

  // === 残局闯关：进度、关卡列表与流程 ===

  function loadPuzzleProgress() {
    var raw = loadString('xiangqi.puzzle.progress', '');
    if (!raw) return {};
    var obj = parse(raw);
    return obj && typeof obj === 'object' ? obj : {};
  }

  function savePuzzleProgress() {
    try {
      localStorage.setItem('xiangqi.puzzle.progress', JSON.stringify(puzzleProgress));
    } catch (e) {
      // ignore
    }
  }

  function starsText(stars) {
    var n = Math.max(0, Math.min(3, stars || 0));
    var s = '';
    for (var i = 0; i < 3; i++) s += i < n ? '★' : '☆';
    return s;
  }

  function recordPuzzleResult(id, stars, hints) {
    var old = puzzleProgress[id];
    if (!old || stars > (old.stars || 0)
        || (stars === (old.stars || 0) && hints < (old.hints || 0))) {
      puzzleProgress[id] = { stars: stars, hints: hints };
      savePuzzleProgress();
    }
  }

  function loadPuzzleLibrary() {
    if (puzzleLibraryLoaded) {
      renderPuzzleList();
      return;
    }
    fetch('puzzles/classic.txt').then(function (resp) {
      if (!resp.ok) throw new Error('HTTP ' + resp.status);
      return resp.text();
    }).then(function (text) {
      var res = parse(chessLoadPuzzles(text));
      if (!res || res.error) {
        puzzleListEl.innerHTML = '<div class="puzzle-empty">关卡库解析失败: '
          + escapeHtml(res && res.error ? res.error : '格式错误') + '</div>';
        return;
      }
      puzzles = res.puzzles || [];
      puzzleLibraryLoaded = true;
      renderPuzzleList();
    }).catch(function (err) {
      puzzleListEl.innerHTML = '<div class="puzzle-empty">关卡库加载失败: '
        + escapeHtml(err && err.message ? err.message : err) + '</div>';
    });
  }

  function renderPuzzleList() {
    if (!puzzleListEl) return;
    if (!puzzles.length) {
      puzzleListEl.innerHTML = '<div class="puzzle-empty">正在加载关卡...</div>';
      return;
    }
    var groups = [
      { key: 'EASY', name: '简单' },
      { key: 'MEDIUM', name: '普通' },
      { key: 'HARD', name: '困难' }
    ];
    var html = '';
    var cleared = 0;
    for (var g = 0; g < groups.length; g++) {
      var list = [];
      for (var i = 0; i < puzzles.length; i++) {
        if (puzzles[i].difficulty === groups[g].key) list.push(puzzles[i]);
      }
      if (!list.length) continue;
      html += '<div class="puzzle-group-title">' + groups[g].name + '（' + list.length + '）</div>';
      for (var j = 0; j < list.length; j++) {
        var p = list[j];
        var prog = puzzleProgress[p.id];
        var stars = prog ? (prog.stars || 0) : 0;
        if (prog) cleared++;
        var active = (currentPuzzle && currentPuzzle.id === p.id) ? ' active' : '';
        html += '<button type="button" class="puzzle-card' + active + '" data-puzzle-id="'
          + escapeHtml(p.id) + '">'
          + '<span class="puzzle-card-title">' + escapeHtml(p.id + ' ' + p.title) + '</span>'
          + '<span class="puzzle-card-meta">' + starsText(stars)
          + (prog ? '' : ' 未通关') + ' · 限' + p.moveLimit + '步'
          + (p.player === 'BLACK' ? ' · 执黑' : '') + '</span>'
          + '</button>';
      }
    }
    puzzleListEl.innerHTML = html;
    if (puzzleSummaryEl) {
      puzzleSummaryEl.textContent = '已通关 ' + cleared + '/' + puzzles.length;
    }
  }

  function setPuzzleUi(active) {
    for (var i = 0; i < toolbarRows.length; i++) {
      toolbarRows[i].classList.toggle('hidden', active);
    }
    puzzleBar.classList.toggle('hidden', !active);
    puzzlePanel.classList.toggle('hidden', !active);
    if (!active) puzzleHintTextEl.classList.add('hidden');
  }

  function updatePuzzleUi() {
    if (!puzzleMode) return;
    if (playAgainBtn) playAgainBtn.textContent = '重来';
    if (viewRecordBtn) viewRecordBtn.style.display = 'none';
    if (!currentPuzzle || !state || !state.puzzleId) {
      puzzleTitleEl.textContent = '请选择关卡';
      puzzleMovesEl.textContent = '';
      puzzleHintBtn.disabled = true;
      puzzleRestartBtn.disabled = !currentPuzzle;
      return;
    }
    puzzleTitleEl.textContent = '关卡 ' + currentPuzzle.id + ' ' + currentPuzzle.title
      + (currentPuzzle.source ? ' · ' + currentPuzzle.source : '')
      + ' · ' + (currentPuzzle.player === 'BLACK' ? '执黑' : '执红');
    puzzleMovesEl.textContent = '步数 ' + (state.moveCount || 0) + '/' + (state.moveLimit || 0)
      + ' · 提示 ' + (state.hintCount || 0) + ' 次';
    puzzleHintBtn.disabled = state.state !== 'PLAYER_TURN';
    puzzleRestartBtn.disabled = false;
  }

  function enterPuzzleMode() {
    cancelAnalysis();
    puzzleMode = true;
    reviewing = false;
    reviewRecordJson = null;
    reviewPly = 0;
    reviewState = null;
    overlayDismissed = false;
    currentPuzzle = null;
    currentHint = null;
    puzzleResultShown = '';
    puzzleOverlayMessage = '';
    setPuzzleUi(true);
    puzzleTitleEl.textContent = '请选择关卡';
    puzzleMovesEl.textContent = '';
    puzzleHintBtn.disabled = true;
    puzzleRestartBtn.disabled = true;
    puzzleHintTextEl.classList.add('hidden');
    puzzleHintTextEl.textContent = '';
    if (state) renderCurrent();
    statusEl.textContent = '请选择残局关卡';
    loadPuzzleLibrary();
    renderPuzzleList();
  }

  function exitPuzzleMode() {
    puzzleMode = false;
    currentPuzzle = null;
    currentHint = null;
    puzzleOverlayMessage = '';
    puzzleHintTextEl.classList.add('hidden');
    setPuzzleUi(false);
    if (playAgainBtn) playAgainBtn.textContent = '再来一局';
    if (viewRecordBtn) viewRecordBtn.style.display = '';
    startNewGame(difficultyIndex);
  }

  function startPuzzle(id) {
    cancelAnalysis();
    resetWorker();
    reviewing = false;
    reviewRecordJson = null;
    reviewPly = 0;
    reviewState = null;
    overlayDismissed = false;
    analysisMap = {};
    analysisProgressEl.textContent = '未分析';
    prevLastMoveKey = null;
    prevGameOver = '';
    prevInCheck = false;
    prevPieceCount = null;
    currentHint = null;
    puzzleResultShown = '';
    puzzleOverlayMessage = '';
    puzzleHintTextEl.classList.add('hidden');
    puzzleHintTextEl.textContent = '';
    var res = parse(chessStartPuzzle(id));
    if (!res || res.error) {
      window.alert('开始关卡失败: ' + (res && res.error ? res.error : '未知错误'));
      return;
    }
    puzzleMode = true;
    setPuzzleUi(true);
    for (var i = 0; i < puzzles.length; i++) {
      if (puzzles[i].id === id) {
        currentPuzzle = puzzles[i];
        break;
      }
    }
    render(res);
    renderPuzzleList();
  }

  function handlePuzzleGameOver(s) {
    puzzleResultShown = s.gameOver;
    var playerRed = s.playerColor === 'RED';
    var win = playerRed ? s.result === 'RED_WIN' : s.result === 'BLACK_WIN';
    if (win && currentPuzzle) {
      var hints = s.hintCount || 0;
      var stars = hints === 0 ? 3 : (hints === 1 ? 2 : 1);
      recordPuzzleResult(currentPuzzle.id, stars, hints);
      puzzleOverlayMessage = '闯关成功！\n' + currentPuzzle.id + ' ' + currentPuzzle.title
        + '\n获得 ' + starsText(stars) + '（提示 ' + hints + ' 次，步数 '
        + (s.moveCount || 0) + '/' + (s.moveLimit || 0) + '）';
      renderPuzzleList();
    } else {
      puzzleOverlayMessage = '闯关失败\n' + (s.gameOver || '');
    }
  }

  // === Web Worker ===

  function createWorker() {
    worker = new Worker('js/ai-worker.js');
    worker.onmessage = onWorkerMessage;
    worker.onerror = function (e) {
      console.error('Worker 错误', e);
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
    if (data.type === 'aiResult') {
      if (data.requestId !== pendingRequestId) return;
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
    } else if (data.type === 'analysisPly') {
      if (!analysisRunning || data.requestId !== analysisRequestId) return;
      if (data.analysis) {
        analysisMap[data.analysis.ply] = data.analysis;
        refreshMoveList();
        updateEvalForPly(reviewing ? reviewPly : lastPly());
      }
      analysisNext++;
      if (analysisNext >= analysisTotal) {
        finishAnalysis(true);
      } else {
        analysisProgressEl.textContent = '分析中 ' + analysisNext + '/' + analysisTotal;
        requestNextAnalysisPly();
      }
    }
  }

  function maybeDispatchAi() {
    if (!state || state.state !== 'AI_THINKING' || workerBusy) return;
    var raw = chessPendingAiRequest();
    if (!raw) return;
    var req = parse(raw);
    if (!req) return;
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

  // === 音效 ===

  var audioCtx = null;

  function ensureAudio() {
    if (!audioCtx) {
      var AC = window.AudioContext || window.webkitAudioContext;
      if (AC) audioCtx = new AC();
    }
    if (audioCtx && audioCtx.state === 'suspended') audioCtx.resume();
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
    if (!puzzleMode) saveRecentLocal();

    // 残局结束结算
    if (puzzleMode && state.state === 'GAME_OVER' && state.gameOver
        && state.gameOver !== puzzleResultShown) {
      handlePuzzleGameOver(state);
    }

    // 对局结束自动进入复盘（末步）
    if (!puzzleMode && state.state === 'GAME_OVER' && state.gameOver && !reviewing) {
      reviewRecordJson = chessExportRecord();
      var rec = parse(reviewRecordJson);
      reviewPly = rec && rec.moves ? rec.moves.length : 0;
      reviewing = true;
      reviewState = parse(chessReplayState(reviewRecordJson, reviewPly));
      overlayDismissed = false;
    }

    playStateSounds(state);
    renderCurrent();
    refreshMoveList();
    maybeDispatchAi();
  }

  function renderCurrent() {
    if (!state) return;
    var boardState = reviewing && reviewState ? reviewState : state;
    renderer.render(boardState, puzzleMode && !reviewing ? currentHint : null);

    if (reviewing) {
      statusEl.textContent = '复盘模式';
      var rec = parse(reviewRecordJson || chessExportRecord());
      var total = rec && rec.moves ? rec.moves.length : 0;
      reviewInfoEl.textContent = '复盘 第 ' + reviewPly + ' / ' + total + ' 步';
    } else {
      var statusText = state.status || '';
      if (state.inCheck && state.state !== 'GAME_OVER') statusText += ' · 将军！';
      statusEl.textContent = statusText;
      reviewInfoEl.textContent = puzzleMode ? '残局闯关' : '对局进行中';
    }

    // 结束浮层
    if (state.state === 'GAME_OVER' && state.gameOver && !overlayDismissed
        && (!puzzleMode || state.puzzleId)) {
      overlayMessage.textContent = (puzzleMode && puzzleOverlayMessage)
        ? puzzleOverlayMessage : state.gameOver;
      overlay.classList.remove('hidden');
    } else {
      overlay.classList.add('hidden');
    }

    updateActionButtons();
    updatePuzzleUi();
    updateEvalForPly(reviewing ? reviewPly : 0);
  }

  function updateActionButtons() {
    var playerTurn = state && state.state === 'PLAYER_TURN' && !reviewing;
    undoBtn.disabled = reviewing || !state || !state.canUndo;
    resignBtn.disabled = !playerTurn;
    drawBtn.disabled = !playerTurn;
    exitReviewBtn.disabled = !reviewing || (state && state.state === 'GAME_OVER');
    analyzeBtn.disabled = analysisRunning || (state && state.state === 'AI_THINKING');
    cancelAnalysisBtn.disabled = !analysisRunning;
  }

  // === 棋谱列表与复盘 ===

  function lastPly() {
    var rec = parse(reviewing && reviewRecordJson ? reviewRecordJson : chessExportRecord());
    return rec && rec.moves ? rec.moves.length : 0;
  }

  function refreshMoveList() {
    if (!moveListEl) return;
    var recJson = reviewing && reviewRecordJson ? reviewRecordJson : chessExportRecord();
    var rec = parse(recJson);
    if (!rec || !rec.moves) return;
    var highlight = reviewing ? reviewPly : rec.moves.length;
    var html = '';
    for (var i = 0; i < rec.moves.length; i++) {
      var mr = rec.moves[i];
      var pa = analysisMap[i + 1];
      var cls = '';
      var marker = '';
      var score = '';
      if (pa) {
        if (pa.classification === 'BLUNDER') { cls = ' blunder'; marker = ' ??'; }
        else if (pa.classification === 'MISTAKE') { cls = ' mistake'; marker = ' ?'; }
        score = ' (' + (pa.redScore >= 0 ? '+' : '') + pa.redScore + ')';
      }
      var active = (highlight === i + 1) ? ' active' : '';
      html += '<div class="move-item' + cls + active + '" data-ply="' + (i + 1) + '">'
        + (i + 1) + '. ' + escapeHtml(mr.notation || '') + marker + score + '</div>';
    }
    moveListEl.innerHTML = html;
    var activeEl = moveListEl.querySelector('.move-item.active');
    if (activeEl && activeEl.scrollIntoView) {
      activeEl.scrollIntoView({ block: 'nearest' });
    }
  }

  function jumpToPly(ply) {
    if (!state || state.state === 'AI_THINKING') return;
    if (!reviewing) {
      reviewRecordJson = chessExportRecord();
      reviewing = true;
    }
    var rec = parse(reviewRecordJson);
    var total = rec && rec.moves ? rec.moves.length : 0;
    reviewPly = Math.max(0, Math.min(ply, total));
    reviewState = parse(chessReplayState(reviewRecordJson, reviewPly));
    overlayDismissed = true;
    renderCurrent();
    refreshMoveList();
  }

  function exitReview() {
    if (!reviewing) return;
    if (state && state.state === 'GAME_OVER') return;
    reviewing = false;
    reviewPly = 0;
    reviewState = null;
    renderCurrent();
    refreshMoveList();
  }

  // === 分析 ===

  function updateEvalForPly(ply) {
    var pa = ply >= 1 ? analysisMap[ply] : null;
    if (!pa) {
      evalFillEl.style.width = '50%';
      evalLabelEl.textContent = '评估: -';
      return;
    }
    var clamped = Math.max(-1000, Math.min(1000, pa.redScore));
    evalFillEl.style.width = (50 + clamped / 20) + '%';
    var mark = pa.classification === 'BLUNDER' ? ' 严重失误'
      : pa.classification === 'MISTAKE' ? ' 失误' : '';
    evalLabelEl.textContent = '评估: ' + (pa.redScore >= 0 ? '+' : '') + pa.redScore
      + (pa.bestNotation ? '  最佳: ' + pa.bestNotation : '') + mark;
  }

  function startAnalysis() {
    if (analysisRunning) return;
    if (state && state.state === 'AI_THINKING') return;
    var recJson = reviewing && reviewRecordJson ? reviewRecordJson : chessExportRecord();
    var rec = parse(recJson);
    if (!rec || !rec.moves || rec.moves.length === 0) {
      window.alert('当前没有可分析的着法');
      return;
    }
    analysisMap = {};
    analysisRecordJson = recJson;
    analysisTotal = rec.moves.length;
    analysisNext = 0;
    analysisRequestId++;
    analysisRunning = true;
    analysisProgressEl.textContent = '分析中 0/' + analysisTotal;
    refreshMoveList();
    updateActionButtons();
    requestNextAnalysisPly();
  }

  function requestNextAnalysisPly() {
    if (!analysisRunning) return;
    if (analysisNext >= analysisTotal) {
      finishAnalysis(true);
      return;
    }
    worker.postMessage({
      type: 'analyzePly',
      requestId: analysisRequestId,
      recordJson: analysisRecordJson,
      plyIndex: analysisNext
    });
  }

  function finishAnalysis(completed) {
    analysisRunning = false;
    analysisProgressEl.textContent = completed ? '分析完成' : '分析已取消';
    updateActionButtons();
  }

  function cancelAnalysis() {
    if (!analysisRunning) return;
    analysisRunning = false;
    analysisRequestId++;
    analysisProgressEl.textContent = '分析已取消';
    updateActionButtons();
  }

  // === 交互 ===

  function handleCellClick(clientX, clientY) {
    if (!state || reviewing) return;
    var rect = canvas.getBoundingClientRect();
    if (rect.width === 0 || rect.height === 0) return;
    var x = (clientX - rect.left) * WIDTH / rect.width;
    var y = (clientY - rect.top) * HEIGHT / rect.height;
    var col = renderer.toCol(x);
    var row = renderer.toRow(y);
    if (row < 0 || row >= 10 || col < 0 || col >= 9) return;
    if (puzzleMode) {
      currentHint = null;
      puzzleHintTextEl.classList.add('hidden');
    }
    render(parse(chessClickCell(row, col)));
  }

  function startNewGame(diffIdx) {
    cancelAnalysis();
    resetWorker();
    reviewing = false;
    reviewRecordJson = null;
    reviewPly = 0;
    reviewState = null;
    overlayDismissed = false;
    analysisMap = {};
    analysisProgressEl.textContent = '未分析';
    prevLastMoveKey = null;
    prevGameOver = '';
    prevInCheck = false;
    prevPieceCount = null;
    currentHint = null;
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
    if (puzzleMode && currentPuzzle) {
      startPuzzle(currentPuzzle.id);
    } else {
      startNewGame(difficultyIndex);
    }
  });

  viewRecordBtn.addEventListener('click', function () {
    overlayDismissed = true;
    renderCurrent();
    refreshMoveList();
  });

  difficultySelect.addEventListener('change', function () {
    var v = parseInt(difficultySelect.value, 10);
    difficultyIndex = isNaN(v) ? 1 : v;
    saveString('xiangqi.difficulty', String(difficultyIndex));
    startNewGame(difficultyIndex);
  });

  undoBtn.addEventListener('click', function () {
    if (reviewing || !state || !state.canUndo) return;
    render(parse(chessUndo()));
  });

  resignBtn.addEventListener('click', function () {
    if (!state || state.state !== 'PLAYER_TURN' || reviewing) return;
    if (!window.confirm('确定认输吗？')) return;
    render(parse(chessResign()));
  });

  drawBtn.addEventListener('click', function () {
    if (!state || state.state !== 'PLAYER_TURN' || reviewing) return;
    if (!window.confirm('确定和棋吗？')) return;
    render(parse(chessAgreeDraw()));
  });

  soundBtn.addEventListener('click', function () {
    soundOn = !soundOn;
    saveString('xiangqi.sound', soundOn ? 'on' : 'off');
    updateSoundButton();
    if (soundOn) playSound('move');
  });

  // 复盘导航
  navFirstBtn.addEventListener('click', function () { jumpToPly(0); });
  navPrevBtn.addEventListener('click', function () {
    var cur = reviewing ? reviewPly : lastPly();
    if (cur <= 0) return;
    jumpToPly(cur - 1);
  });
  navNextBtn.addEventListener('click', function () {
    var cur = reviewing ? reviewPly : lastPly();
    jumpToPly(cur + 1);
  });
  navLastBtn.addEventListener('click', function () { jumpToPly(lastPly()); });
  exitReviewBtn.addEventListener('click', exitReview);

  moveListEl.addEventListener('click', function (e) {
    var target = e.target;
    while (target && target !== moveListEl && !(target.classList && target.classList.contains('move-item'))) {
      target = target.parentNode;
    }
    if (!target || target === moveListEl) return;
    var ply = parseInt(target.getAttribute('data-ply'), 10);
    if (!isNaN(ply)) jumpToPly(ply);
  });

  // 棋谱保存/打开
  saveRecordBtn.addEventListener('click', function () {
    var json = chessExportRecord();
    var blob = new Blob([json], { type: 'application/json' });
    var url = URL.createObjectURL(blob);
    var a = document.createElement('a');
    var d = new Date();
    var ts = d.getFullYear() + ('0' + (d.getMonth() + 1)).slice(-2) + ('0' + d.getDate()).slice(-2)
      + '-' + ('0' + d.getHours()).slice(-2) + ('0' + d.getMinutes()).slice(-2)
      + ('0' + d.getSeconds()).slice(-2);
    a.href = url;
    a.download = '对局-' + ts + '.xq.json';
    document.body.appendChild(a);
    a.click();
    document.body.removeChild(a);
    setTimeout(function () { URL.revokeObjectURL(url); }, 1000);
  });

  openRecordBtn.addEventListener('click', function () {
    recordFileInput.click();
  });

  recordFileInput.addEventListener('change', function () {
    var file = recordFileInput.files && recordFileInput.files[0];
    if (!file) return;
    file.text().then(function (text) {
      var res = parse(chessLoadRecord(text));
      if (!res || res.error) {
        window.alert('打开棋谱失败: ' + (res && res.error ? res.error : '格式错误'));
      } else {
        cancelAnalysis();
        reviewing = false;
        reviewRecordJson = null;
        reviewPly = 0;
        reviewState = null;
        overlayDismissed = false;
        analysisMap = {};
        analysisProgressEl.textContent = '未分析';
        render(res);
      }
      recordFileInput.value = '';
    }).catch(function (err) {
      window.alert('读取文件失败: ' + err);
      recordFileInput.value = '';
    });
  });

  // FEN 导入导出
  importFenBtn.addEventListener('click', function () {
    var current = chessExportFen();
    var fen = window.prompt('输入 FEN 局面（非法 FEN 不会改变当前对局）', current);
    if (fen === null) return;
    var res = parse(chessImportFen(fen.trim()));
    if (!res || res.error) {
      window.alert('FEN 非法: ' + (res && res.error ? res.error : '格式错误'));
      return;
    }
    cancelAnalysis();
    reviewing = false;
    reviewRecordJson = null;
    reviewPly = 0;
    reviewState = null;
    overlayDismissed = false;
    analysisMap = {};
    analysisProgressEl.textContent = '未分析';
    render(res);
  });

  exportFenBtn.addEventListener('click', function () {
    var fen = chessExportFen();
    try {
      if (navigator.clipboard && navigator.clipboard.writeText) {
        navigator.clipboard.writeText(fen).catch(function () {});
      }
    } catch (e) {
      // ignore
    }
    window.prompt('当前局面 FEN（已尝试复制到剪贴板）', fen);
  });

  // 分析按钮
  analyzeBtn.addEventListener('click', startAnalysis);
  cancelAnalysisBtn.addEventListener('click', cancelAnalysis);

  // 残局闯关
  puzzleModeBtn.addEventListener('click', enterPuzzleMode);
  puzzleBackBtn.addEventListener('click', exitPuzzleMode);
  puzzleRestartBtn.addEventListener('click', function () {
    if (!puzzleMode || !currentPuzzle) return;
    startPuzzle(currentPuzzle.id);
  });
  puzzleHintBtn.addEventListener('click', function () {
    if (!puzzleMode || !currentPuzzle) return;
    var hint = parse(chessHint());
    if (!hint || hint.fromRow === undefined) {
      puzzleHintTextEl.textContent = '当前无法提示（请等待轮到你走子）';
      puzzleHintTextEl.classList.remove('hidden');
      return;
    }
    currentHint = hint;
    var latest = parse(chessPuzzleState());
    if (latest && !latest.error) state = latest;
    render(state);
    puzzleHintTextEl.textContent = '提示：' + (hint.fromSolution ? '按解法走 ' : '引擎推荐 ')
      + '(' + hint.fromRow + ',' + hint.fromCol + ') → (' + hint.toRow + ',' + hint.toCol + ')'
      + (currentPuzzle.hint ? '  ' + currentPuzzle.hint : '');
    puzzleHintTextEl.classList.remove('hidden');
  });
  puzzleListEl.addEventListener('click', function (e) {
    var target = e.target;
    while (target && target !== puzzleListEl
        && !(target.classList && target.classList.contains('puzzle-card'))) {
      target = target.parentNode;
    }
    if (!target || target === puzzleListEl) return;
    var id = target.getAttribute('data-puzzle-id');
    if (id) startPuzzle(id);
  });

  // === 初始化 ===

  difficultySelect.value = String(difficultyIndex);
  updateSoundButton();
  createWorker();
  loadPuzzleLibrary();

  if ('serviceWorker' in navigator) {
    window.addEventListener('load', function () {
      navigator.serviceWorker.register('sw.js').catch(function (err) {
        console.warn('Service Worker 注册失败', err);
      });
    });
  }

  (function init() {
    var restored = false;
    try {
      chessGetState();
      var recent = localStorage.getItem('xiangqi.recent');
      if (recent) {
        var res = parse(chessLoadRecord(recent));
        if (res && res.error) console.warn('恢复最近对局返回错误', res.error);
        if (res && !res.error) {
          restored = true;
          render(res);
        }
      }
    } catch (e) {
      console.error('恢复最近对局失败', e);
      restored = false;
    }
    if (!restored) {
      startNewGame(difficultyIndex);
    }
  })();
})();
