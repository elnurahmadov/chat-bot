package az.ingress.core.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.SQLRestriction;

@Getter
@Setter
@Entity
@Table(name = "conversation")
@SQLRestriction("deleted = false")
public class Conversation extends BaseEntity {

    @Column(name = "employee_username", nullable = false, length = 100)
    private String employeeUsername;

    @Column(name = "title", length = 255)
    private String title;
}
