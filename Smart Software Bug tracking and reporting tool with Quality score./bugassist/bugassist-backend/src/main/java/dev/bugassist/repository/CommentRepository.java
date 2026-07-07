package dev.bugassist.repository;

import dev.bugassist.domain.Comment;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CommentRepository extends JpaRepository<Comment, String> { }
