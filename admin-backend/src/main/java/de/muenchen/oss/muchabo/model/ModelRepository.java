package de.muenchen.oss.muchabo.model;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/// Retrieves existing models without modifying them.
public interface ModelRepository extends JpaRepository<Model, UUID> {
}
