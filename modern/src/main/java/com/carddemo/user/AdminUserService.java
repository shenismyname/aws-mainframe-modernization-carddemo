package com.carddemo.user;

import com.carddemo.domain.UserSecurity;
import com.carddemo.repository.UserSecurityRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Slice;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Java equivalent of {@code COUSR00C} (list), {@code COUSR01C} (add),
 * {@code COUSR02C} (update), and {@code COUSR03C} (delete) on {@code USRSEC}.
 */
@Service
public class AdminUserService {

    public static final int PAGE_SIZE = 10;

    public static final String MSG_USER_ID_EMPTY = "User ID can NOT be empty...";
    public static final String MSG_FIRST_NAME_EMPTY = "First Name can NOT be empty...";
    public static final String MSG_LAST_NAME_EMPTY = "Last Name can NOT be empty...";
    public static final String MSG_PASSWORD_EMPTY = "Password can NOT be empty...";
    public static final String MSG_USER_TYPE_EMPTY = "User Type can NOT be empty...";
    public static final String MSG_USER_EXISTS = "User ID already exist...";
    public static final String MSG_USER_NOT_FOUND = "User ID NOT found...";
    public static final String MSG_MODIFY_TO_UPDATE = "Please modify to update ...";

    public record UserSummary(String userId, String firstName, String lastName, String userType) {
        public static UserSummary from(UserSecurity u) {
            return new UserSummary(u.getUserId(), u.getFirstName(), u.getLastName(), u.getUserType());
        }
    }

    public record UserListPage(
            int pageNumber,
            boolean hasNextPage,
            boolean hasPrevPage,
            List<UserSummary> users) {
    }

    public record UserMutationResult(
            boolean success,
            int httpStatus,
            String message,
            UserSummary user) {

        public static UserMutationResult ok(int status, String message, UserSummary user) {
            return new UserMutationResult(true, status, message, user);
        }

        public static UserMutationResult error(int status, String message) {
            return new UserMutationResult(false, status, message, null);
        }
    }

    private final UserSecurityRepository userSecurityRepository;

    public AdminUserService(UserSecurityRepository userSecurityRepository) {
        this.userSecurityRepository = userSecurityRepository;
    }

    @Transactional(readOnly = true)
    public UserListPage listUsers(String startUserId, int pageNumber) {
        int page = Math.max(1, pageNumber);
        PageRequest pageable = PageRequest.of(page - 1, PAGE_SIZE);
        Slice<UserSecurity> slice = (startUserId == null || startUserId.isBlank())
                ? userSecurityRepository.findAllByOrderByUserIdAsc(pageable)
                : userSecurityRepository.findByUserIdGreaterThanEqualOrderByUserIdAsc(
                        startUserId.trim().toUpperCase(Locale.ROOT), pageable);

        List<UserSummary> pageItems = slice.getContent().stream()
                .map(UserSummary::from)
                .toList();
        return new UserListPage(page, slice.hasNext(), page > 1, pageItems);
    }

    @Transactional(readOnly = true)
    public Optional<UserSummary> getUser(String userId) {
        if (isBlank(userId)) {
            return Optional.empty();
        }
        return userSecurityRepository.findById(userId.trim().toUpperCase(Locale.ROOT)).map(UserSummary::from);
    }

    @Transactional
    public UserMutationResult addUser(
            String userId, String firstName, String lastName, String password, String userType) {
        String validationError = validateFieldsForAdd(userId, firstName, lastName, password, userType);
        if (validationError != null) {
            return UserMutationResult.error(400, validationError);
        }
        String normalizedId = userId.trim().toUpperCase(Locale.ROOT);
        String cleanFirst = firstName.trim();
        String cleanLast = lastName.trim();
        String normalizedPwd = password.trim().toUpperCase(Locale.ROOT);
        String normalizedType = userType.trim().toUpperCase(Locale.ROOT);

        int inserted = userSecurityRepository.insertIfAbsent(
                normalizedId, cleanFirst, cleanLast, normalizedPwd, normalizedType);
        if (inserted == 0) {
            return UserMutationResult.error(409, MSG_USER_EXISTS);
        }
        UserSummary summary = new UserSummary(normalizedId, cleanFirst, cleanLast, normalizedType);
        return UserMutationResult.ok(201, "User " + normalizedId + " has been added ...", summary);
    }

    @Transactional
    public UserMutationResult updateUser(
            String userId, String firstName, String lastName, String password, String userType) {
        String validationError = validateFieldsForUpdate(userId, firstName, lastName, password, userType);
        if (validationError != null) {
            return UserMutationResult.error(400, validationError);
        }
        String normalizedId = userId.trim().toUpperCase(Locale.ROOT);
        Optional<UserSecurity> existingOpt = userSecurityRepository.findById(normalizedId);
        if (existingOpt.isEmpty()) {
            return UserMutationResult.error(404, MSG_USER_NOT_FOUND);
        }
        UserSecurity existing = existingOpt.get();
        String newFirst = firstName.trim();
        String newLast = lastName.trim();
        String newPwd = password.trim().toUpperCase(Locale.ROOT);
        String newType = userType.trim().toUpperCase(Locale.ROOT);

        boolean modified = !newFirst.equals(existing.getFirstName())
                || !newLast.equals(existing.getLastName())
                || !newPwd.equals(existing.getPassword())
                || !newType.equals(existing.getUserType());
        if (!modified) {
            return UserMutationResult.error(400, MSG_MODIFY_TO_UPDATE);
        }

        existing.setFirstName(newFirst);
        existing.setLastName(newLast);
        existing.setPassword(newPwd);
        existing.setUserType(newType);
        UserSecurity saved = userSecurityRepository.save(existing);
        return UserMutationResult.ok(200, "User " + normalizedId + " has been updated ...", UserSummary.from(saved));
    }

    @Transactional
    public UserMutationResult deleteUser(String userId) {
        if (isBlank(userId)) {
            return UserMutationResult.error(400, MSG_USER_ID_EMPTY);
        }
        String normalizedId = userId.trim().toUpperCase(Locale.ROOT);
        Optional<UserSecurity> existingOpt = userSecurityRepository.findById(normalizedId);
        if (existingOpt.isEmpty()) {
            return UserMutationResult.error(404, MSG_USER_NOT_FOUND);
        }
        userSecurityRepository.deleteById(normalizedId);
        return UserMutationResult.ok(
                200, "User " + normalizedId + " has been deleted ...", UserSummary.from(existingOpt.get()));
    }

    private String validateFieldsForAdd(
            String userId, String firstName, String lastName, String password, String userType) {
        if (isBlank(firstName)) {
            return MSG_FIRST_NAME_EMPTY;
        }
        if (isBlank(lastName)) {
            return MSG_LAST_NAME_EMPTY;
        }
        if (isBlank(userId)) {
            return MSG_USER_ID_EMPTY;
        }
        if (isBlank(password)) {
            return MSG_PASSWORD_EMPTY;
        }
        if (isBlank(userType)) {
            return MSG_USER_TYPE_EMPTY;
        }
        return null;
    }

    private String validateFieldsForUpdate(
            String userId, String firstName, String lastName, String password, String userType) {
        if (isBlank(userId)) {
            return MSG_USER_ID_EMPTY;
        }
        return validateFieldsForAdd(userId, firstName, lastName, password, userType);
    }

    private static boolean isBlank(String s) {
        return s == null || s.trim().isEmpty();
    }
}
