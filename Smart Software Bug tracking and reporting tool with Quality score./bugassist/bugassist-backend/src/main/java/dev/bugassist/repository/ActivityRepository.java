package dev.bugassist.repository;

import dev.bugassist.domain.Activity;
import org.springframework.data.jpa.repository.JpaRepository;

// Desirable 2 (per-bug activity history): plain CRUD for the activity log rows.
public interface ActivityRepository extends JpaRepository<Activity, String> { }
