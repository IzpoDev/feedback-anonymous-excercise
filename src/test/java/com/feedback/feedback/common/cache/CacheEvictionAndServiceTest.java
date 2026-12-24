package com.feedback.feedback.common.cache;

import com.feedback.feedback.common.util.DeepgramService;
import com.feedback.feedback.common.util.JwtUtil;
import com.feedback.feedback.common.util.StorageService;
import com.feedback.feedback.common.util.UserCacheService;
import com.feedback.feedback.config.CustomerUserDetailService;
import com.feedback.feedback.modules.auth.controller.dto.ForgotPasswordRequestDto;
import com.feedback.feedback.modules.auth.entity.TokenPasswordResetEntity;
import com.feedback.feedback.modules.auth.repository.TokenPasswordResetRepository;
import com.feedback.feedback.modules.auth.service.impl.AuthServiceImpl;
import com.feedback.feedback.modules.feedback.model.entity.FeedbackEntity;
import com.feedback.feedback.modules.feedback.repository.FeedbackRepository;
import com.feedback.feedback.modules.feedback.service.impl.FeedbackServiceImpl;
import com.feedback.feedback.modules.privilege.entity.PrivilegeEntity;
import com.feedback.feedback.modules.privilege.entity.RolePrivilegeEntity;
import com.feedback.feedback.modules.privilege.repository.PrivilegeRepository;
import com.feedback.feedback.modules.privilege.repository.RolePrivilegeRepository;
import com.feedback.feedback.modules.role.model.entity.RoleEntity;
import com.feedback.feedback.modules.role.repository.RoleRepository;
import com.feedback.feedback.modules.role.service.impl.RoleServiceImpl;
import com.feedback.feedback.modules.user.model.dto.UserCacheDto;
import com.feedback.feedback.modules.user.model.dto.UserRequestDto;
import com.feedback.feedback.modules.user.model.entity.UserEntity;
import com.feedback.feedback.modules.user.repository.UserRepository;
import com.feedback.feedback.modules.user.service.impl.UserServiceImpl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.env.Environment;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.multipart.MultipartFile;

import javax.sql.DataSource;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CacheEvictionAndServiceTest {

    @Mock private UserRepository userRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private RoleRepository roleRepository;
    @Mock private JwtUtil jwtUtil;
    @Mock private StorageService storageService;
    @Mock private CacheEvictionService cacheEvictionService;

    @Mock private AuthenticationManager authenticationManager;
    @Mock private TokenPasswordResetRepository tokenPasswordResetRepository;
    @Mock private Environment environment;
    @Mock private DataSource dataSource;
    @Mock private RedisConnectionFactory redisConnectionFactory;

    @Mock private FeedbackRepository feedbackRepository;
    @Mock private DeepgramService deepgramService;

    @Mock private PrivilegeRepository privilegeRepository;
    @Mock private RolePrivilegeRepository rolePrivilegeRepository;

    @Mock private UserCacheService userCacheService;

    @Test
    void updateUserEvictsOldAndNewUsernameAndUserCaches() {
        UserServiceImpl userService = new UserServiceImpl(
                userRepository, passwordEncoder, roleRepository, jwtUtil, storageService, cacheEvictionService
        );

        RoleEntity ownerRole = new RoleEntity();
        ownerRole.setId(2L);
        ownerRole.setName("OWNER");

        UserEntity existing = new UserEntity();
        existing.setId(1L);
        existing.setUsername("oldUser");
        existing.setEmail("old@mail.com");
        existing.setActive(true);
        existing.setRole(ownerRole);

        when(userRepository.existsByIdAndActiveTrue(1L)).thenReturn(true);
        when(userRepository.findById(1L)).thenReturn(Optional.of(existing));
        when(userRepository.save(any(UserEntity.class))).thenAnswer(inv -> inv.getArgument(0));
        when(jwtUtil.generateToken("newUser", "OWNER")).thenReturn("jwt-token");

        UserRequestDto request = new UserRequestDto("newUser", "new@mail.com", "secret123");
        var response = userService.updateUser(1L, request);

        assertEquals("newUser", response.getUser().getUsername());
        verify(cacheEvictionService).evictUserCaches(1L, "oldUser", "newUser");
    }

    @Test
    void deleteUserDeactivatesActiveUserAndEvictsOnlyThatUser() {
        UserServiceImpl userService = new UserServiceImpl(
                userRepository, passwordEncoder, roleRepository, jwtUtil, storageService, cacheEvictionService
        );

        UserEntity activeUser = new UserEntity();
        activeUser.setId(7L);
        activeUser.setUsername("john");
        activeUser.setActive(true);

        when(userRepository.existsByIdAndActiveTrue(7L)).thenReturn(true);
        when(userRepository.findById(7L)).thenReturn(Optional.of(activeUser));

        userService.deleteUser(7L);

        assertEquals(Boolean.FALSE, activeUser.getActive());
        verify(userRepository).save(activeUser);
        verify(cacheEvictionService).evictUserCaches(7L, "john", null);
        verify(cacheEvictionService, never()).evictAllUserDetails();
    }

    @Test
    void resetPasswordEvictsUserDetailsCache() {
        AuthServiceImpl authService = new AuthServiceImpl(
                userRepository, authenticationManager, jwtUtil, tokenPasswordResetRepository,
                passwordEncoder, environment, dataSource, cacheEvictionService, redisConnectionFactory
        );

        UserEntity user = new UserEntity();
        user.setId(3L);
        user.setUsername("maria");
        user.setEmail("maria@mail.com");

        TokenPasswordResetEntity resetToken = new TokenPasswordResetEntity();
        resetToken.setToken("tok-123");
        resetToken.setExpireDate(LocalDateTime.now().plusMinutes(30));
        resetToken.setUsed(false);

        when(tokenPasswordResetRepository.findByToken("tok-123")).thenReturn(Optional.of(resetToken));
        when(userRepository.findByEmail("maria@mail.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.encode("newPass123")).thenReturn("{bcrypt}encoded");

        ForgotPasswordRequestDto dto = new ForgotPasswordRequestDto("tok-123", "maria@mail.com", "newPass123");
        authService.resetPassword(dto);

        verify(cacheEvictionService).evictUserDetails("maria");
    }

    @Test
    void assignAndRemovePrivilegeEvictRoleAndUserDetailsCaches() {
        RoleServiceImpl roleService = new RoleServiceImpl(
                privilegeRepository, rolePrivilegeRepository, roleRepository, cacheEvictionService
        );

        RoleEntity role = new RoleEntity();
        role.setId(1L);
        role.setName("ADMIN");

        PrivilegeEntity privilege = new PrivilegeEntity();
        privilege.setId(2L);
        privilege.setName("DELETE_FEEDBACK");

        when(rolePrivilegeRepository.findByRoleIdAndPrivilegesId(1L, 2L)).thenReturn(Optional.empty());
        when(roleRepository.findById(1L)).thenReturn(Optional.of(role));
        when(privilegeRepository.findById(2L)).thenReturn(Optional.of(privilege));

        roleService.assignPrivilegeToRole(1L, 2L);
        verify(cacheEvictionService, times(1)).evictRoleCaches(1L);

        RolePrivilegeEntity rp = new RolePrivilegeEntity();
        rp.setRole(role);
        rp.setPrivilege(privilege);
        rp.setActive(true);
        when(rolePrivilegeRepository.findByRoleAndPrivilegeAndActive(role, privilege, true)).thenReturn(Optional.of(rp));

        roleService.removePrivilegeFromRole(1L, 2L);
        verify(cacheEvictionService, times(2)).evictRoleCaches(1L);
    }

    @Test
    void createFeedbackWithAudioInvalidatesRecipientFeedbackCache() {
        FeedbackServiceImpl feedbackService = new FeedbackServiceImpl(
                feedbackRepository, userRepository, deepgramService, cacheEvictionService
        );

        MultipartFile audio = mock(MultipartFile.class);
        when(audio.isEmpty()).thenReturn(false);
        when(deepgramService.transcribeAudio(audio)).thenReturn("Muy buena presentación");

        UserEntity recipient = new UserEntity();
        recipient.setId(9L);
        recipient.setUsername("owner9");
        when(userRepository.getReferenceById(9L)).thenReturn(recipient);
        when(feedbackRepository.save(any(FeedbackEntity.class))).thenAnswer(inv -> {
            FeedbackEntity entity = inv.getArgument(0);
            entity.setId(99L);
            return entity;
        });

        feedbackService.createFeedbackWithAudio(audio, 9L);

        verify(cacheEvictionService).evictFeedbackCaches(null, 9L);
    }

    @Test
    void disabledCachedUserProducesDisabledUserDetails() {
        CustomerUserDetailService detailService = new CustomerUserDetailService(userCacheService);
        when(userCacheService.getUserDataForCache("inactiveUser"))
                .thenReturn(new UserCacheDto("inactiveUser", "{bcrypt}x", false, List.of("ROLE_OWNER")));

        UserDetails details = detailService.loadUserByUsername("inactiveUser");

        assertFalse(details.isEnabled());
    }
}
