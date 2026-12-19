package com.scaleflow.notification.service;

import com.scaleflow.common.exception.DuplicateResourceException;
import com.scaleflow.common.exception.ResourceNotFoundException;
import com.scaleflow.notification.domain.NotificationTemplate;
import com.scaleflow.notification.dto.NotificationDtos.*;
import com.scaleflow.notification.exception.InvalidTemplateException;
import com.scaleflow.notification.repository.NotificationTemplateRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class NotificationTemplateService {

    private final NotificationTemplateRepository templateRepository;
    private final TemplateRenderer renderer;

    public NotificationTemplateService(NotificationTemplateRepository templateRepository, TemplateRenderer renderer) {
        this.templateRepository = templateRepository;
        this.renderer = renderer;
    }

    @Transactional
    public TemplateResponse create(CreateTemplateRequest req) {
        String code = req.templateCode().trim().toUpperCase();
        if (templateRepository.existsByTemplateCodeIgnoreCase(code)) {
            throw new DuplicateResourceException("Template with code '" + code + "' already exists");
        }
        renderer.validateSyntax(req.subjectTemplate());
        renderer.validateSyntax(req.bodyTemplate());

        NotificationTemplate template = new NotificationTemplate(
                UUID.randomUUID(), code, req.name().trim(), req.channel(),
                req.subjectTemplate(), req.bodyTemplate()
        );
        templateRepository.save(template);
        return toResponse(template);
    }

    @Transactional
    public TemplateResponse update(UUID id, UpdateTemplateRequest req) {
        NotificationTemplate template = getEntity(id);
        renderer.validateSyntax(req.subjectTemplate());
        renderer.validateSyntax(req.bodyTemplate());
        template.update(req.name().trim(), req.channel(), req.subjectTemplate(), req.bodyTemplate());
        templateRepository.save(template);
        return toResponse(template);
    }

    @Transactional
    public TemplateResponse setActive(UUID id, boolean active) {
        NotificationTemplate template = getEntity(id);
        template.setActive(active);
        templateRepository.save(template);
        return toResponse(template);
    }

    @Transactional(readOnly = true)
    public List<TemplateResponse> listAll() {
        return templateRepository.findAll().stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public TemplateResponse getById(UUID id) {
        return toResponse(getEntity(id));
    }

    @Transactional(readOnly = true)
    public RenderedTemplateResponse preview(UUID id, Map<String, String> variables) {
        NotificationTemplate template = getEntity(id);
        return renderTemplateEntity(template, variables);
    }

    @Transactional(readOnly = true)
    public RenderedTemplateResponse renderActiveByCode(String templateCode, Map<String, String> variables) {
        NotificationTemplate template = templateRepository.findByTemplateCodeIgnoreCase(templateCode.trim())
                .orElseThrow(() -> new ResourceNotFoundException("Notification template not found: " + templateCode));
        if (!template.isActive()) {
            throw new InvalidTemplateException("Notification template is inactive: " + templateCode);
        }
        return renderTemplateEntity(template, variables);
    }

    @Transactional(readOnly = true)
    public UUID resolveTemplateId(String templateCode) {
        return templateRepository.findByTemplateCodeIgnoreCase(templateCode.trim())
                .map(NotificationTemplate::getId)
                .orElse(null);
    }

    private RenderedTemplateResponse renderTemplateEntity(NotificationTemplate template, Map<String, String> variables) {
        String subject = renderer.render(template.getSubjectTemplate(), variables);
        String body = renderer.render(template.getBodyTemplate(), variables);
        return new RenderedTemplateResponse(template.getTemplateCode(), template.getChannel(), subject, body);
    }

    private NotificationTemplate getEntity(UUID id) {
        return templateRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Notification template not found: " + id));
    }

    private TemplateResponse toResponse(NotificationTemplate t) {
        return new TemplateResponse(
                t.getId(), t.getTemplateCode(), t.getName(), t.getChannel(),
                t.getSubjectTemplate(), t.getBodyTemplate(), t.isActive(),
                t.getCreatedAt(), t.getUpdatedAt()
        );
    }
}
