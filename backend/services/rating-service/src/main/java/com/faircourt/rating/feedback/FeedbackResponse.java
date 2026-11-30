package com.faircourt.rating.feedback;

/** Answer after a stored feedback: only the stored fit (design section 3.1). */
public record FeedbackResponse(FeedbackFit fit) {}
