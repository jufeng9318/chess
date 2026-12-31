/* 中国象棋 Canvas 棋盘绘制（无业务状态，仅根据状态对象渲染） */
(function (global) {
  'use strict';

  var CELL = 60;
  var PADDING = 40;
  var ROWS = 10;
  var COLS = 9;
  var WIDTH = 560;
  var HEIGHT = 620;
  var PIECE_RADIUS = CELL * 0.45;

  var RED_FONT = '28px XiangqiKai, KaiTi, STKaiti, "Kaiti SC", serif';
  var BLACK_FONT = '28px XiangqiFang, FangSong, STFangsong, "Songti SC", serif';
  var RIVER_FONT = 'bold 22px XiangqiKai, KaiTi, STKaiti, serif';

  function BoardRenderer(canvas) {
    this.canvas = canvas;
    this.ctx = canvas.getContext('2d');
    this.state = null;
    this.dpr = 1;
    this.setupCanvas();
  }

  BoardRenderer.prototype.setupCanvas = function () {
    var dpr = global.devicePixelRatio || 1;
    this.dpr = dpr;
    this.canvas.width = Math.round(WIDTH * dpr);
    this.canvas.height = Math.round(HEIGHT * dpr);
  };

  BoardRenderer.prototype.toX = function (col) { return PADDING + col * CELL; };
  BoardRenderer.prototype.toY = function (row) { return PADDING + row * CELL; };
  BoardRenderer.prototype.toRow = function (y) { return Math.round((y - PADDING) / CELL); };
  BoardRenderer.prototype.toCol = function (x) { return Math.round((x - PADDING) / CELL); };

  BoardRenderer.prototype.render = function (state) {
    this.state = state;
    var dpr = global.devicePixelRatio || 1;
    if (this.dpr !== dpr || this.canvas.width !== Math.round(WIDTH * dpr)) {
      this.setupCanvas();
    }
    var ctx = this.ctx;
    ctx.setTransform(this.dpr, 0, 0, this.dpr, 0, 0);
    ctx.clearRect(0, 0, WIDTH, HEIGHT);
    this.drawBackground(ctx);
    this.drawGrid(ctx);
    this.drawMarks(ctx);
    this.drawLastMove(ctx);
    this.drawPieces(ctx);
    this.drawHighlights(ctx);
  };

  BoardRenderer.prototype.drawBackground = function (ctx) {
    ctx.fillStyle = '#C4954A';
    ctx.fillRect(0, 0, WIDTH, HEIGHT);
    ctx.strokeStyle = 'rgba(184, 133, 58, 0.15)';
    ctx.lineWidth = 1;
    for (var x = 0; x < WIDTH; x += 15) {
      ctx.beginPath();
      ctx.moveTo(x, 0);
      ctx.lineTo(x, HEIGHT);
      ctx.stroke();
    }
  };

  BoardRenderer.prototype.drawGrid = function (ctx) {
    ctx.strokeStyle = '#5C3A1E';
    ctx.lineWidth = 2;
    var left = PADDING;
    var right = PADDING + 8 * CELL;
    for (var r = 0; r <= 9; r++) {
      var y = PADDING + r * CELL;
      ctx.beginPath();
      ctx.moveTo(left, y);
      ctx.lineTo(right, y);
      ctx.stroke();
    }
    for (var c = 0; c <= 8; c++) {
      var x = PADDING + c * CELL;
      ctx.beginPath();
      if (c === 0 || c === 8) {
        ctx.moveTo(x, PADDING);
        ctx.lineTo(x, PADDING + 9 * CELL);
      } else {
        ctx.moveTo(x, PADDING);
        ctx.lineTo(x, PADDING + 4 * CELL);
        ctx.moveTo(x, PADDING + 5 * CELL);
        ctx.lineTo(x, PADDING + 9 * CELL);
      }
      ctx.stroke();
    }
    this.drawPalace(ctx, 3, 5, 0, 2);
    this.drawPalace(ctx, 3, 5, 7, 9);
  };

  BoardRenderer.prototype.drawPalace = function (ctx, c1, c2, r1, r2) {
    var x1 = this.toX(c1), x2 = this.toX(c2);
    var y1 = this.toY(r1), y2 = this.toY(r2);
    ctx.beginPath();
    ctx.moveTo(x1, y1);
    ctx.lineTo(x2, y2);
    ctx.moveTo(x1, y2);
    ctx.lineTo(x2, y1);
    ctx.stroke();
  };

  BoardRenderer.prototype.drawMarks = function (ctx) {
    ctx.fillStyle = '#5C3A1E';
    ctx.font = RIVER_FONT;
    ctx.textAlign = 'center';
    ctx.textBaseline = 'middle';
    var midY = this.toY(4) + 35;
    ctx.fillText('楚 河', 190, midY);
    ctx.fillText('漢 界', 400, midY);

    var marks = [
      [3, 0], [3, 2], [3, 4], [3, 6], [3, 8],
      [6, 0], [6, 2], [6, 4], [6, 6], [6, 8],
      [2, 1], [2, 7], [7, 1], [7, 7]
    ];
    for (var i = 0; i < marks.length; i++) {
      this.drawPositionMark(ctx, marks[i][0], marks[i][1]);
    }
  };

  BoardRenderer.prototype.drawPositionMark = function (ctx, row, col) {
    var cx = this.toX(col), cy = this.toY(row);
    ctx.strokeStyle = '#5C3A1E';
    ctx.lineWidth = 1.5;
    var off = 5, len = 9;
    ctx.beginPath();
    // 左上
    ctx.moveTo(cx - off - len, cy - off);
    ctx.lineTo(cx - off, cy - off);
    ctx.lineTo(cx - off, cy - off - len);
    // 右上
    ctx.moveTo(cx + off + len, cy - off);
    ctx.lineTo(cx + off, cy - off);
    ctx.lineTo(cx + off, cy - off - len);
    // 左下
    ctx.moveTo(cx - off - len, cy + off);
    ctx.lineTo(cx - off, cy + off);
    ctx.lineTo(cx - off, cy + off + len);
    // 右下
    ctx.moveTo(cx + off + len, cy + off);
    ctx.lineTo(cx + off, cy + off);
    ctx.lineTo(cx + off, cy + off + len);
    ctx.stroke();
  };

  BoardRenderer.prototype.drawLastMove = function (ctx) {
    var state = this.state;
    if (!state || !state.lastMove) return;
    var pts = [
      [state.lastMove.fromRow, state.lastMove.fromCol],
      [state.lastMove.toRow, state.lastMove.toCol]
    ];
    ctx.save();
    ctx.strokeStyle = 'rgba(255, 215, 0, 0.85)';
    ctx.lineWidth = 2.5;
    for (var i = 0; i < pts.length; i++) {
      var cx = this.toX(pts[i][1]);
      var cy = this.toY(pts[i][0]);
      var s = PIECE_RADIUS + 3;
      var l = 10;
      ctx.beginPath();
      // 四个角的 L 形标记
      ctx.moveTo(cx - s + l, cy - s); ctx.lineTo(cx - s, cy - s); ctx.lineTo(cx - s, cy - s + l);
      ctx.moveTo(cx + s - l, cy - s); ctx.lineTo(cx + s, cy - s); ctx.lineTo(cx + s, cy - s + l);
      ctx.moveTo(cx - s + l, cy + s); ctx.lineTo(cx - s, cy + s); ctx.lineTo(cx - s, cy + s - l);
      ctx.moveTo(cx + s - l, cy + s); ctx.lineTo(cx + s, cy + s); ctx.lineTo(cx + s, cy + s - l);
      ctx.stroke();
    }
    ctx.restore();
  };

  BoardRenderer.prototype.drawPieces = function (ctx) {
    var state = this.state;
    if (!state || !state.pieces) return;
    for (var i = 0; i < state.pieces.length; i++) {
      this.drawPiece(ctx, state.pieces[i]);
    }
  };

  BoardRenderer.prototype.drawPiece = function (ctx, p) {
    var cx = this.toX(p.col);
    var cy = this.toY(p.row);
    var isRed = p.color === 'RED';
    var bg = isRed ? '#E84040' : '#1A1A3E';
    var textColor = isRed ? '#FFF5E0' : '#E0E0E0';
    var borderColor = isRed ? '#8B0000' : '#0D0D2B';

    ctx.save();
    ctx.shadowColor = 'rgba(0, 0, 0, 0.35)';
    ctx.shadowBlur = 6;
    ctx.shadowOffsetY = 2;
    ctx.beginPath();
    ctx.arc(cx, cy, PIECE_RADIUS, 0, Math.PI * 2);
    ctx.fillStyle = bg;
    ctx.fill();
    ctx.restore();

    ctx.beginPath();
    ctx.arc(cx, cy, PIECE_RADIUS, 0, Math.PI * 2);
    ctx.strokeStyle = borderColor;
    ctx.lineWidth = 2.5;
    ctx.stroke();

    ctx.beginPath();
    ctx.arc(cx, cy, PIECE_RADIUS - 4, 0, Math.PI * 2);
    ctx.strokeStyle = 'rgba(255, 255, 255, 0.2)';
    ctx.lineWidth = 1;
    ctx.stroke();

    ctx.font = isRed ? RED_FONT : BLACK_FONT;
    ctx.fillStyle = textColor;
    ctx.textAlign = 'center';
    ctx.textBaseline = 'middle';
    ctx.fillText(p.char, cx, cy + 1);
  };

  BoardRenderer.prototype.drawHighlights = function (ctx) {
    var state = this.state;
    if (!state) return;

    // 残局提示：起点/终点蓝圈与连线
    if (state.hintMove) {
      var hm = state.hintMove;
      var hfx = this.toX(hm.fromCol), hfy = this.toY(hm.fromRow);
      var htx = this.toX(hm.toCol), hty = this.toY(hm.toRow);
      ctx.save();
      ctx.strokeStyle = '#00E5FF';
      ctx.lineWidth = 4;
      ctx.beginPath();
      ctx.arc(hfx, hfy, PIECE_RADIUS + 6, 0, Math.PI * 2);
      ctx.stroke();
      ctx.beginPath();
      ctx.arc(htx, hty, PIECE_RADIUS + 6, 0, Math.PI * 2);
      ctx.stroke();
      ctx.lineWidth = 3;
      ctx.beginPath();
      ctx.moveTo(hfx, hfy);
      ctx.lineTo(htx, hty);
      ctx.stroke();
      ctx.fillStyle = '#00E5FF';
      ctx.beginPath();
      ctx.arc(htx, hty, 7, 0, Math.PI * 2);
      ctx.fill();
      ctx.restore();
    }

    // 被将军方将帅高亮
    if (state.inCheck && state.turn && state.pieces) {
      for (var i = 0; i < state.pieces.length; i++) {
        var p = state.pieces[i];
        if (p.type === 'KING' && p.color === state.turn) {
          var kx = this.toX(p.col), ky = this.toY(p.row);
          ctx.save();
          ctx.strokeStyle = '#FF2D2D';
          ctx.lineWidth = 4;
          ctx.shadowColor = 'rgba(255, 45, 45, 0.8)';
          ctx.shadowBlur = 12;
          ctx.beginPath();
          ctx.arc(kx, ky, PIECE_RADIUS + 4, 0, Math.PI * 2);
          ctx.stroke();
          ctx.restore();
          break;
        }
      }
    }

    // 选中框
    if (state.selected) {
      var sx = this.toX(state.selected.col), sy = this.toY(state.selected.row);
      ctx.save();
      ctx.strokeStyle = '#FFD700';
      ctx.lineWidth = 3;
      ctx.beginPath();
      ctx.arc(sx, sy, PIECE_RADIUS + 4, 0, Math.PI * 2);
      ctx.stroke();
      ctx.restore();
    }

    // 合法落点
    if (state.validMoves) {
      for (var j = 0; j < state.validMoves.length; j++) {
        var m = state.validMoves[j];
        var tx = this.toX(m.toCol), ty = this.toY(m.toRow);
        var occupied = false;
        if (state.pieces) {
          for (var k = 0; k < state.pieces.length; k++) {
            var q = state.pieces[k];
            if (q.row === m.toRow && q.col === m.toCol) { occupied = true; break; }
          }
        }
        if (occupied) {
          ctx.save();
          ctx.strokeStyle = '#FF4444';
          ctx.lineWidth = 3;
          ctx.beginPath();
          ctx.arc(tx, ty, PIECE_RADIUS + 4, 0, Math.PI * 2);
          ctx.stroke();
          ctx.restore();
        } else {
          ctx.save();
          ctx.fillStyle = 'rgba(68, 255, 68, 0.65)';
          ctx.beginPath();
          ctx.arc(tx, ty, 8, 0, Math.PI * 2);
          ctx.fill();
          ctx.restore();
        }
      }
    }
  };

  global.XiangqiBoard = {
    BoardRenderer: BoardRenderer,
    CELL: CELL,
    PADDING: PADDING,
    ROWS: ROWS,
    COLS: COLS,
    WIDTH: WIDTH,
    HEIGHT: HEIGHT
  };
})(window);
