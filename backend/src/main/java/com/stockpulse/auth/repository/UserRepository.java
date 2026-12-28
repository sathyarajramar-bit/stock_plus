package com.stockpulse.auth.repository;

import com.stockpulse.auth.entity.User;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserRepository extends JpaRepository<User, Long> {

    /** @param email must already be normalised with {@link User#normalizeEmail} */
    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);

    /** @param pattern a lower-case LIKE pattern matched against email and name */
    @Query("select u from User u where lower(u.email) like :pattern escape '\\' or lower(u.fullName) like :pattern escape '\\'")
    Page<User> search(@Param("pattern") String pattern, Pageable pageable);
}
