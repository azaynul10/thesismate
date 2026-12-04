package com.thesismate.dto;

import java.util.List;

/** F23: everything the release page shows for one project group. repository is empty until a repository is linked. */
public record ReleaseOverviewView(
        ProjectRepositoryView repository,
        List<GithubAccountView> members,
        List<PhaseReleaseView> phases) {
}
