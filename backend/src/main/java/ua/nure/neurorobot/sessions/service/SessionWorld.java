package ua.nure.neurorobot.sessions.service;

/** World and seed a session is bound to. */
public record SessionWorld(String worldKey, String worldVersion, long sessionSeed) {}
