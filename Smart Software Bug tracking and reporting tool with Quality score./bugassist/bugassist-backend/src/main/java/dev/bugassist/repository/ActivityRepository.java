package dev.bugassist.repository;

import dev.bugassist.domain.Activity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ActivityRepository extends JpaRepository<Activity, String> { }
