package br.edu.ifsp.funxyApp.security;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.List;

// todas as exceções nos controllers passam por esse handler
@RestControllerAdvice
public class ExcecaoApiHandler {

    public record ErroResponse(List<String> erros) {}

    // handler para argumentos inválidos passados nos controllers ( erro HTTP 400)
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErroResponse> tratarValidacao(
            MethodArgumentNotValidException exception
    ) {
        List<String> mensagens = exception.getBindingResult()
                .getFieldErrors()
                .stream()
                .map(erro -> erro.getField() + ": " + erro.getDefaultMessage())
                .toList(); // retorna os campos dos erro ea mensagem em uma lista

        return ResponseEntity.badRequest() // retorna como response entity para tratamento no cliente ( json praticamente )
                .body(new ErroResponse(mensagens));
    }
    // handler caso haja conflitos com as regras do banco (ERRO HTTP 409)
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ErroResponse> tratarIntegridade(
            DataIntegrityViolationException exception
    ) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(new ErroResponse(List.of(
                        "Não foi possível salvar: os dados conflitam com as regras do cadastro."
                )));
    }
}