package dev.bugassist.repository;

import dev.bugassist.domain.Comment;
import org.springframework.data.jpa.repository.JpaRepository;

// store for the comments people leave on a bug - base CRUD does the job.
public interface CommentRepository extends JpaRepository<Comment, String> { }
