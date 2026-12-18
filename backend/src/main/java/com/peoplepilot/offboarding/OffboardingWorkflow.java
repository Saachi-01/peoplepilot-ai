package com.peoplepilot.offboarding;

import com.peoplepilot.employee.Employee;
import jakarta.persistence.*;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "offboarding_workflows")
public class OffboardingWorkflow {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "employee_id", nullable = false)
    private Employee employee;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private OffboardingStatus status = OffboardingStatus.INITIATED;

    @Column(name = "exit_type", nullable = false, length = 40)
    private String exitType;

    @Column(name = "exit_reason", nullable = false, length = 500)
    private String exitReason;

    @Column(name = "resignation_date", nullable = false)
    private LocalDate resignationDate;

    @Column(name = "last_working_day", nullable = false)
    private LocalDate lastWorkingDay;

    @Column(name = "reporting_manager_id")
    private UUID reportingManagerId;

    @Column(name = "initiated_by", nullable = false)
    private UUID initiatedBy;

    @Column(name = "progress_percent", nullable = false)
    private int progressPercent = 0;

    @Column(name = "manager_cleared", nullable = false)
    private boolean managerCleared = false;

    @Column(name = "asset_returned", nullable = false)
    private boolean assetReturned = false;

    @Column(name = "it_cleared", nullable = false)
    private boolean itCleared = false;

    @Column(name = "hr_cleared", nullable = false)
    private boolean hrCleared = false;

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Version
    @Column(nullable = false)
    private Long version = 0L;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public UUID getOrganizationId() {
        return organizationId;
    }

    public void setOrganizationId(UUID organizationId) {
        this.organizationId = organizationId;
    }

    public Employee getEmployee() {
        return employee;
    }

    public void setEmployee(Employee employee) {
        this.employee = employee;
    }

    public OffboardingStatus getStatus() {
        return status;
    }

    public void setStatus(OffboardingStatus status) {
        this.status = status;
    }

    public String getExitType() {
        return exitType;
    }

    public void setExitType(String exitType) {
        this.exitType = exitType;
    }

    public String getExitReason() {
        return exitReason;
    }

    public void setExitReason(String exitReason) {
        this.exitReason = exitReason;
    }

    public LocalDate getResignationDate() {
        return resignationDate;
    }

    public void setResignationDate(LocalDate resignationDate) {
        this.resignationDate = resignationDate;
    }

    public LocalDate getLastWorkingDay() {
        return lastWorkingDay;
    }

    public void setLastWorkingDay(LocalDate lastWorkingDay) {
        this.lastWorkingDay = lastWorkingDay;
    }

    public UUID getReportingManagerId() {
        return reportingManagerId;
    }

    public void setReportingManagerId(UUID reportingManagerId) {
        this.reportingManagerId = reportingManagerId;
    }

    public UUID getInitiatedBy() {
        return initiatedBy;
    }

    public void setInitiatedBy(UUID initiatedBy) {
        this.initiatedBy = initiatedBy;
    }

    public int getProgressPercent() {
        return progressPercent;
    }

    public void setProgressPercent(int progressPercent) {
        this.progressPercent = progressPercent;
    }

    public boolean isManagerCleared() {
        return managerCleared;
    }

    public void setManagerCleared(boolean managerCleared) {
        this.managerCleared = managerCleared;
    }

    public boolean isAssetReturned() {
        return assetReturned;
    }

    public void setAssetReturned(boolean assetReturned) {
        this.assetReturned = assetReturned;
    }

    public boolean isItCleared() {
        return itCleared;
    }

    public void setItCleared(boolean itCleared) {
        this.itCleared = itCleared;
    }

    public boolean isHrCleared() {
        return hrCleared;
    }

    public void setHrCleared(boolean hrCleared) {
        this.hrCleared = hrCleared;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public void setStartedAt(Instant startedAt) {
        this.startedAt = startedAt;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }

    public void setCompletedAt(Instant completedAt) {
        this.completedAt = completedAt;
    }

    public Long getVersion() {
        return version;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
