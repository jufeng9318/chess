package com.chess.game;

/**
 * 对局状态机：玩家回合 → AI 思考 → 玩家回合，或进入游戏结束。
 */
public enum GameState {
    PLAYER_TURN,
    AI_THINKING,
    GAME_OVER
}
