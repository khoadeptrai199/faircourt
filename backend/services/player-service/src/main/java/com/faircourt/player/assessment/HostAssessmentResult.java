package com.faircourt.player.assessment;

/** Answer of the internal assessment route: the level now held by the profile. The note is not echoed. */
public record HostAssessmentResult(int band, BandStatus bandStatus) {}
