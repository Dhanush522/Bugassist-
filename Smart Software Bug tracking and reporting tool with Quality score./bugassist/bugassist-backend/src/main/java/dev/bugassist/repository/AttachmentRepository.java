package dev.bugassist.repository;

import dev.bugassist.domain.Attachment;
import org.springframework.data.jpa.repository.JpaRepository;

// just the store for bug screenshot/file attachments - nothing fancy, base CRUD is enough.
public interface AttachmentRepository extends JpaRepository<Attachment, String> { }
