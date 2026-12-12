package br.com.exemplo.cresol;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
@Entity @Table(name="operacoes")
public class Operacao {
 @Id private Long id;
 @Column(nullable=false) private BigDecimal valor;
 @Column(name="criado_em",nullable=false) private LocalDateTime criadoEm;
 protected Operacao(){}
 public Long getId(){return id;}
 public BigDecimal getValor(){return valor;}
 public LocalDateTime getCriadoEm(){return criadoEm;}
}
