package com.thesismate.dto;

import java.util.List;

/** F13: the groups a supervisor approves for the final defense. */
public record DefenseListRequest(List<Long> groupIds) {
}
