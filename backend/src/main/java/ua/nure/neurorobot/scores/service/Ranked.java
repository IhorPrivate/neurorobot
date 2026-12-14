package ua.nure.neurorobot.scores.service;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * One row of a ranked table.
 *
 * @param participantId id of the pupil
 * @param position      competition position, 1-based; equal pupils share it (1, 2, 2, 4)
 * @param value         value of the table for the pupil, scale 3
 */
record Ranked(UUID participantId, int position, BigDecimal value) {
}
