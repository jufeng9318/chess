package com.chess.game.puzzle;

import com.chess.ai.Difficulty;
import com.chess.game.MoveRecord;
import com.chess.model.Color;

import java.util.ArrayList;
import java.util.List;

/**
 * 残局关卡模型。
 */
public class Puzzle {
    public String id;
    public String title;
    public String source;
    public String fen;
    public Color player;
    public int moveLimit;
    public List<MoveRecord> solution = new ArrayList<>();
    public String hint;
    public Difficulty difficulty = Difficulty.MEDIUM;
}
