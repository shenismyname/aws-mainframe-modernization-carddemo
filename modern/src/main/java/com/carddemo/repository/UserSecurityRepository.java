package com.carddemo.repository;

import com.carddemo.domain.UserSecurity;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserSecurityRepository extends JpaRepository<UserSecurity, String> {

    Slice<UserSecurity> findAllByOrderByUserIdAsc(Pageable pageable);

    Slice<UserSecurity> findByUserIdGreaterThanEqualOrderByUserIdAsc(String startUserId, Pageable pageable);
}
