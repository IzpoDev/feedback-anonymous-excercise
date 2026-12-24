package com.feedback.feedback.modules.feedback.service.impl;

import com.feedback.feedback.common.cache.CacheEvictionService;
import com.feedback.feedback.common.cache.CacheNames;
import com.feedback.feedback.common.exception.BusinessLogicException;
import com.feedback.feedback.common.exception.EntityNotFoundException;
import com.feedback.feedback.common.mapper.FeedbackMapper;
import com.feedback.feedback.common.mapper.UserMapper;
import com.feedback.feedback.common.util.DeepgramService;
import com.feedback.feedback.modules.feedback.model.dto.FeedbackRequestDto;
import com.feedback.feedback.modules.feedback.model.dto.FeedbackResponseDto;
import com.feedback.feedback.modules.feedback.model.entity.FeedbackEntity;
import com.feedback.feedback.modules.feedback.repository.FeedbackRepository;
import com.feedback.feedback.modules.feedback.service.FeedbackService;
import com.feedback.feedback.modules.user.model.dto.UserResponseDto;
import com.feedback.feedback.modules.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@Service
@RequiredArgsConstructor
public class FeedbackServiceImpl implements FeedbackService {
    private final FeedbackRepository feedbackRepository;
    private final UserRepository userRepository;
    private final DeepgramService deepgramService;
    private final CacheEvictionService cacheEvictionService;

    @Override
    public FeedbackResponseDto createFeedback(FeedbackRequestDto feedbackRequestDto) {
        if (feedbackRequestDto.getContent().isEmpty()) {
            throw new BusinessLogicException("El contenido del feedback no puede estar vacío");
        }
        FeedbackEntity feedbackEntity = FeedbackMapper.toEntity(feedbackRequestDto);
        feedbackEntity.setRecipient(userRepository.getReferenceById(feedbackRequestDto.getRecipientId()));
        feedbackEntity.setActive(true);
        feedbackEntity = feedbackRepository.save(feedbackEntity);
        cacheEvictionService.evictFeedbackCaches(null, feedbackRequestDto.getRecipientId());
        return FeedbackMapper.toDto(feedbackEntity);
    }

    @Override
    public FeedbackResponseDto createFeedbackWithAudio(MultipartFile audio, Long recipientId) {
        if (audio == null || audio.isEmpty()) {
            throw new BusinessLogicException("Error: El audio no puede ser nulo o estar vacío");
        }
        String content = deepgramService.transcribeAudio(audio);
        FeedbackRequestDto request = new FeedbackRequestDto(content, recipientId);
        return createFeedback(request);
    }

    @Override
    @Cacheable(value = CacheNames.FEEDBACK_BY_ID, key = "#id", sync = true)
    public FeedbackResponseDto getFeedbackById(Long id) {
        FeedbackEntity feedbackEntity = feedbackRepository.findById(id).orElseThrow(
                () -> new EntityNotFoundException("El feedback con id " + id + " no existe")
        );
        return FeedbackMapper.toDto(feedbackEntity);
    }

    @Override
    public List<FeedbackResponseDto> getAllFeedbacks() {
        return FeedbackMapper.toListDto(feedbackRepository.findAll());
    }

    @Override
    @Cacheable(value = CacheNames.FEEDBACKS_BY_RECIPIENT, key = "#recipientId", sync = true)
    public List<FeedbackResponseDto> getAllFeedbacksByRecipientId(Long recipientId) {
        return FeedbackMapper.toListDto(feedbackRepository.findAllByRecipientId(recipientId));
    }

    @Override
    public FeedbackResponseDto updateFeedback(Long id, FeedbackRequestDto feedbackRequestDto) {
        FeedbackEntity feedbackEntity = feedbackRepository.findById(id).orElseThrow(
                () -> new EntityNotFoundException("El feedback con id " + id + " no existe")
        );
        feedbackEntity.setContent(feedbackRequestDto.getContent());
        feedbackRepository.save(feedbackEntity);
        Long recipientId = feedbackEntity.getRecipient() != null ? feedbackEntity.getRecipient().getId() : null;
        cacheEvictionService.evictFeedbackCaches(id, recipientId);
        return FeedbackMapper.toDto(feedbackEntity);
    }

    @Override
    @Cacheable(value = CacheNames.OWNERS, key = "'" + CacheNames.ALL_KEY + "'", sync = true)
    public List<UserResponseDto> getOwners() {
        return userRepository.findByRoleOwnerAndActiveTrue()
                .stream()
                .map(UserMapper::toDto)
                .toList();
    }

    @Override
    public void deleteFeedback(Long id) {
        FeedbackEntity feedbackEntity = feedbackRepository.findById(id).orElseThrow(
                () -> new EntityNotFoundException("El feedback con id " + id + " no existe")
        );
        feedbackEntity.setActive(false);
        feedbackRepository.save(feedbackEntity);
        Long recipientId = feedbackEntity.getRecipient() != null ? feedbackEntity.getRecipient().getId() : null;
        cacheEvictionService.evictFeedbackCaches(id, recipientId);
    }
}
