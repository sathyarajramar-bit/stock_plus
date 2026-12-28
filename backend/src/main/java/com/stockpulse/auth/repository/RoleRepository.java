package com.stockpulse.auth.repository;

import com.stockpulse.auth.entity.Role;
import com.stockpulse.auth.entity.RoleName;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RoleRepository extends JpaRepository<Role, Long> {

    List<Role> findByNameIn(Collection<RoleName> names);
}
