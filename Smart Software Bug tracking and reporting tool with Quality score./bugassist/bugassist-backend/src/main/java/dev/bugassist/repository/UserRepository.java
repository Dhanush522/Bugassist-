package dev.bugassist.repository;

import dev.bugassist.domain.Role;
import dev.bugassist.domain.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, String> {
    Optional<User> findByEmailIgnoreCase(String email);
    boolean existsByEmailIgnoreCase(String email);
    List<User> findByRole(Role role);

    // skips deleted users, null flag = treat as active (old rows before we added the column)
    @Query("select u from User u where u.deleted is null or u.deleted = false")
    List<User> findAllActive();

    // same as above but filtered to one role
    @Query("select u from User u where u.role = :role and (u.deleted is null or u.deleted = false)")
    List<User> findActiveByRole(@Param("role") Role role);
}
