package com.feedback.feedback.common.util;

import com.feedback.feedback.common.cache.CacheNames;
import com.feedback.feedback.modules.privilege.entity.PrivilegeEntity;
import com.feedback.feedback.modules.privilege.repository.RolePrivilegeRepository;
import com.feedback.feedback.modules.user.model.dto.UserCacheDto;
import com.feedback.feedback.modules.user.model.entity.UserEntity;
import com.feedback.feedback.modules.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class UserCacheService {

    private final UserRepository userRepository;
    private final RolePrivilegeRepository rolePrivilegeRepository;

    @Cacheable(value = CacheNames.USER_DETAILS, key = "#username", sync = true)
    public UserCacheDto getUserDataForCache(String username) {
        UserEntity user = userRepository.findByUsername(username).orElseThrow(
                () -> new UsernameNotFoundException("Usuario no encontrado: " + username)
        );
        List<String> authorityLists = new ArrayList<>();
        authorityLists.add("ROLE_" + user.getRole().getName());
        List<PrivilegeEntity> privileges = rolePrivilegeRepository.findPrivilegesByRoleId(user.getRole().getId());
        for (PrivilegeEntity privilege : privileges) {
            authorityLists.add(privilege.getName());
        }
        return new UserCacheDto(
                user.getUsername(),
                user.getPassword(),
                Boolean.TRUE.equals(user.getActive()),
                authorityLists
        );
    }
}
