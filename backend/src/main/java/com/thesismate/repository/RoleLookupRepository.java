package com.thesismate.repository;

import java.util.List;

import org.springframework.data.repository.Repository;

import com.thesismate.model.AppUser;
import com.thesismate.model.Role;

/** F10: finds everyone with a role, for notifications that go to all coordinators. */
public interface RoleLookupRepository extends Repository<AppUser, Long> {

    List<AppUser> findByRole(Role role);
}