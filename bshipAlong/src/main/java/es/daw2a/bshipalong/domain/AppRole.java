package es.daw2a.bshipalong.domain;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "app_role")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AppRole {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, length = 40)
    private String name;

    public AppRole(String name) { this.name = name; }
}