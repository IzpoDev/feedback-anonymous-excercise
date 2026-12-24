package com.feedback.feedback.modules.privilege.service.impl;

import com.feedback.feedback.common.cache.CacheEvictionService;
import com.feedback.feedback.common.cache.CacheNames;
import com.feedback.feedback.common.exception.EntityNotFoundException;
import com.feedback.feedback.common.mapper.PrivilegeMapper;
import com.feedback.feedback.common.mapper.RolePrivilegeMapper;
import com.feedback.feedback.modules.privilege.controller.dto.PrivilegeRequestDto;
import com.feedback.feedback.modules.privilege.controller.dto.PrivilegeResponseDto;
import com.feedback.feedback.modules.privilege.controller.dto.RolePrivilegeResponseDto;
import com.feedback.feedback.modules.privilege.entity.PrivilegeEntity;
import com.feedback.feedback.modules.privilege.entity.RolePrivilegeEntity;
import com.feedback.feedback.modules.privilege.repository.PrivilegeRepository;
import com.feedback.feedback.modules.privilege.repository.RolePrivilegeRepository;
import com.feedback.feedback.modules.privilege.service.PrivilegeService;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class PrivilegeServiceImpl implements PrivilegeService {
    private final PrivilegeRepository privilegeRepository;
    private final RolePrivilegeRepository rolePrivilegeRepository;
    private final CacheEvictionService cacheEvictionService;

    @Override
    public PrivilegeResponseDto createPrivilege(PrivilegeRequestDto privilegeRequestDto) {
        if (!privilegeRepository.existsByName(privilegeRequestDto.getName())) {
            PrivilegeEntity pv = PrivilegeMapper.toEntity(privilegeRequestDto);
            pv.setActive(true);
            PrivilegeEntity saved = privilegeRepository.save(pv);
            cacheEvictionService.evictPrivilegeCaches(saved.getId());
            return PrivilegeMapper.toDto(saved);
        }
        throw new RuntimeException("El privilegio ya existe");
    }

    @Override
    @Cacheable(value = CacheNames.PRIVILEGE_BY_ID, key = "#id", sync = true)
    public PrivilegeResponseDto getPrivilegeById(Long id) {
        return PrivilegeMapper.toDto(privilegeRepository.findById(id).orElseThrow(
                () -> new EntityNotFoundException("El privilegio con id " + id + " no existe")
        ));
    }

    @Override
    public PrivilegeResponseDto updatePrivilege(Long id, PrivilegeRequestDto privilegeRequestDto) {
        PrivilegeEntity pv = privilegeRepository.findById(id).orElseThrow(
                () -> new EntityNotFoundException("El privilegio con id " + id + " no existe")
        );
        pv.setName(privilegeRequestDto.getName());
        pv.setDescription(privilegeRequestDto.getDescription());
        PrivilegeEntity saved = privilegeRepository.save(pv);
        cacheEvictionService.evictPrivilegeCaches(id);
        return PrivilegeMapper.toDto(saved);
    }

    @Override
    @Cacheable(value = CacheNames.PRIVILEGES_ALL, key = "'" + CacheNames.ALL_KEY + "'", sync = true)
    public List<PrivilegeResponseDto> getAllPrivileges() {
        return PrivilegeMapper.toListDto(privilegeRepository.findAll());
    }

    @Override
    @Cacheable(value = CacheNames.ROLES_PRIVILEGES, key = "'" + CacheNames.ALL_KEY + "'", sync = true)
    public List<RolePrivilegeResponseDto> getRolesWithPrivilege() {
        List<RolePrivilegeEntity> rolesWithPrivilege = rolePrivilegeRepository.findAll();
        return RolePrivilegeMapper.toListDto(rolesWithPrivilege);
    }

    @Override
    public void deletePrivilege(Long id) {
        PrivilegeEntity pv = privilegeRepository.findById(id).orElseThrow(
                () -> new EntityNotFoundException("El privilegio con id " + id + " no existe")
        );
        pv.setActive(false);
        privilegeRepository.save(pv);
        cacheEvictionService.evictPrivilegeCaches(id);
    }
}
