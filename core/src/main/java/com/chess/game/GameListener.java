package com.chess.game;

import com.chess.model.Move;
import com.chess.model.Piece;

import java.util.List;

/**
 * 对局状态变化的 UI 回调接口。
 * 桌面端实现为 JavaFX 更新，Web 端实现为 Canvas 重绘。
 */
public interface GameListener {
    /** 棋盘局面变化（走子、悔棋、重开） */
    void onBoardChanged();

    /** 选子/落点提示变化；selected 为 null 表示取消选中 */
    void onSelectionChanged(Piece selected, List<Move> validMoves);

    /** 状态栏文案变化 */
    void onStatusChanged(String status);

    /** 对局结束，message 为展示给玩家的结束语 */
    void onGameOver(String message);
}
