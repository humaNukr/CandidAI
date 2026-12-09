package ua.edu.ukma.candidai.user.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import ua.edu.ukma.candidai.user.UserRole;
import ua.edu.ukma.candidai.user.model.User;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface UserRepository extends JpaRepository<User, UUID> {

    Optional<User> findByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCase(String email);

    // Ignore passwordless seed placeholders when checking whether a login-capable user exists for a role
    boolean existsByRoleAndPasswordHashIsNotNull(UserRole role);

    List<User> findByRole(UserRole role);
}
