package co.edu.uts.carhard.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import co.edu.uts.carhard.model.RolNombre;
import co.edu.uts.carhard.repository.UsuarioRepository;

@Configuration
public class WebConfig implements WebMvcConfigurer {

	private final UsuarioRepository usuarios;

	public WebConfig(UsuarioRepository usuarios) {
		this.usuarios = usuarios;
	}

	@Override
	public void addInterceptors(InterceptorRegistry registry) {
		registry.addInterceptor(new AuthInterceptor(null, usuarios)).addPathPatterns("/**")
				.excludePathPatterns("/", "/login", "/css/**", "/js/**", "/img/**", "/error", "/favicon.ico");
		registry.addInterceptor(new AuthInterceptor(RolNombre.ADMIN, usuarios)).addPathPatterns("/admin/**");
		registry.addInterceptor(new AuthInterceptor(RolNombre.RECEPCIONISTA, usuarios)).addPathPatterns("/recepcion/**");
		registry.addInterceptor(new AuthInterceptor(RolNombre.MECANICO, usuarios)).addPathPatterns("/mecanico/**");
		registry.addInterceptor(new AuthInterceptor(RolNombre.JEFE_TALLER, usuarios)).addPathPatterns("/jefe/**");
		registry.addInterceptor(new AuthInterceptor(RolNombre.CLIENTE, usuarios)).addPathPatterns("/cliente/**");
	}
}
