package com.iiuc.ums.settings.service;

import com.iiuc.ums.settings.entity.SystemSetting;
import com.iiuc.ums.settings.repository.SystemSettingRepository;
import com.iiuc.ums.shared.audit.AuditService;
import com.iiuc.ums.shared.exception.BusinessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

/** Reads and updates the numeric system settings created by migration V9. */
@Service
@Transactional(readOnly = true)
public class SettingsService {

    public static final String MAX_CREDITS = "max_credits_per_semester";
    public static final String ATTENDANCE_WARNING = "attendance_warning_percent";
    public static final String ATTENDANCE_EDIT_DAYS = "attendance_edit_days";
    public static final String INVOICE_DUE_DAYS = "invoice_due_days";

    private static final Map<String, Integer> DEFAULTS = Map.of(MAX_CREDITS, 21, ATTENDANCE_WARNING, 75,
            ATTENDANCE_EDIT_DAYS, 7, INVOICE_DUE_DAYS, 30);

    private final SystemSettingRepository repository;
    private final AuditService auditService;

    public SettingsService(SystemSettingRepository repository, AuditService auditService) {
        this.repository = repository;
        this.auditService = auditService;
    }

    public int getInt(String key) {
        return repository.findById(key).map(s -> parse(s.getValue(), DEFAULTS.getOrDefault(key, 0)))
                .orElse(DEFAULTS.getOrDefault(key, 0));
    }

    public List<SystemSetting> all() {
        return repository.findAllByOrderByKeyAsc();
    }

    @Transactional
    public void update(Map<String, String> values) {
        for (Map.Entry<String, String> entry : values.entrySet()) {
            SystemSetting setting = repository.findById(entry.getKey())
                    .orElseThrow(() -> new BusinessException("Unknown setting: " + entry.getKey()));
            String value = entry.getValue() == null ? "" : entry.getValue().trim();
            if (!value.matches("\\d{1,4}")) {
                throw new BusinessException("'" + setting.getDescription() + "' must be a whole number (0-9999).");
            }
            if (!value.equals(setting.getValue())) {
                auditService.record("UPDATE_SETTING", "SETTING", null, setting.getKey() + ": " + setting.getValue() + " -> " + value);
                setting.setValue(value);
            }
        }
    }

    private static int parse(String value, int fallback) {
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }
}
