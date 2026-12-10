package ua.nure.neurorobot.attempts.service;

/** Totals over the attempts of a session, for the dashboard. */
public record AttemptTotals(int attempts, int successful, int collisions, int dangerousDecisions, int otherMistakes) {}
