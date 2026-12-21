package com.carddemo.repository;

import com.carddemo.domain.UserSecurity;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserSecurityRepository extends JpaRepository<UserSecurity, String> {

    Slice<UserSecurity> findAllByOrderByUserIdAsc(Pageable pageable);

    Slice<UserSecurity> findByUserIdGreaterThanEqualOrderByUserIdAsc(String startUserId, Pageable pageable);

    @Modifying
    @Query(value = """
            INSERT INTO user_security (user_id, first_name, last_name, password, user_type)
            VALUES (:userId, :firstName, :lastName, :password, :userType)
            ON CONFLICT (user_id) DO NOTHING
            """, nativeQuery = true)
    int insertIfAbsent(
            @Param("userId") String userId,
            @Param("firstName") String firstName,
            @Param("lastName") String lastName,
            @Param("password") String password,
            @Param("userType") String userType);
}
