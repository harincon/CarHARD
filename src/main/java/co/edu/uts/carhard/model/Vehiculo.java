package co.edu.uts.carhard.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "vehiculos")
public class Vehiculo {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "id_vehiculo")
	private Long id;

	@Column(nullable = false, unique = true, length = 10)
	private String placa;

	@Column(nullable = false, length = 50)
	private String marca;

	@Column(nullable = false, length = 50)
	private String modelo;

	@Column(nullable = false)
	private int anio;

	@Column(length = 30)
	private String color;

	@Column(length = 30)
	private String vin;

	@Column(nullable = false)
	private int kilometraje;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "id_cliente", nullable = false)
	private Cliente cliente;

	public Long getId() { return id; }
	public void setId(Long id) { this.id = id; }
	public String getPlaca() { return placa; }
	public void setPlaca(String placa) { this.placa = placa; }
	public String getMarca() { return marca; }
	public void setMarca(String marca) { this.marca = marca; }
	public String getModelo() { return modelo; }
	public void setModelo(String modelo) { this.modelo = modelo; }
	public int getAnio() { return anio; }
	public void setAnio(int anio) { this.anio = anio; }
	public String getColor() { return color; }
	public void setColor(String color) { this.color = color; }
	public String getVin() { return vin; }
	public void setVin(String vin) { this.vin = vin; }
	public int getKilometraje() { return kilometraje; }
	public void setKilometraje(int kilometraje) { this.kilometraje = kilometraje; }
	public Cliente getCliente() { return cliente; }
	public void setCliente(Cliente cliente) { this.cliente = cliente; }
}
