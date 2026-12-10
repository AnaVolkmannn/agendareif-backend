package com.reif.agenda_api.service;

import com.reif.agenda_api.model.Client;
import com.reif.agenda_api.model.Professional;
import com.reif.agenda_api.model.Scheduling;
import com.reif.agenda_api.model.ServiceOffering;
import com.reif.agenda_api.repository.ClientRepository;
import com.reif.agenda_api.repository.ProfessionalRepository;
import com.reif.agenda_api.repository.SchedulingRepository;
import com.reif.agenda_api.repository.ServiceOfferingRepository;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Service
public class SchedulingService {

    private final SchedulingRepository schedulingRepository;
    private final ClientRepository clientRepository;
    private final ProfessionalRepository professionalRepository;
    private final ServiceOfferingRepository serviceOfferingRepository;
    private final SchedulingEmailService schedulingEmailService;

    public SchedulingService(SchedulingRepository schedulingRepository,
                              ClientRepository clientRepository,
                              ProfessionalRepository professionalRepository,
                              ServiceOfferingRepository serviceOfferingRepository,
                              SchedulingEmailService schedulingEmailService) {
        this.schedulingRepository = schedulingRepository;
        this.clientRepository = clientRepository;
        this.professionalRepository = professionalRepository;
        this.serviceOfferingRepository = serviceOfferingRepository;
        this.schedulingEmailService = schedulingEmailService;
    }

    @Transactional
    public Scheduling create(Long clientId, Long professionalId, Long serviceId, LocalDateTime scheduledAt,
                             String imageUrl, String observation) {
        Client client = clientRepository.findById(clientId)
                .orElseThrow(() -> new EntityNotFoundException("Cliente não encontrado: " + clientId));

        Professional professional = professionalRepository.findById(professionalId)
                .orElseThrow(() -> new EntityNotFoundException("Profissional não encontrado: " + professionalId));

        ServiceOffering service = serviceOfferingRepository.findById(serviceId)
                .orElseThrow(() -> new EntityNotFoundException("Serviço não encontrado: " + serviceId));

        // Cancelado não ocupa a agenda: o cálculo de horários livres já os
        // ignora, e sem esse filtro aqui um cancelamento passava a bloquear
        // para sempre os horários vizinhos — a tela oferecia o horário e a
        // criação recusava.
        boolean hasConflict = schedulingRepository
                .findByProfessionalIdAndScheduledAtBetween(
                        professionalId,
                        scheduledAt.minusMinutes(service.getDurationMinutes()),
                        scheduledAt.plusMinutes(service.getDurationMinutes()))
                .stream()
                .anyMatch(existente -> !existente.isCanceled());

        if (hasConflict) {
            throw new IllegalStateException("Profissional já possui agendamento nesse horário.");
        }

        Scheduling scheduling = new Scheduling();
        scheduling.setClient(client);
        scheduling.setProfessional(professional);
        scheduling.setService(service);
        scheduling.setScheduledAt(scheduledAt);
        // Imagem de inspiração é opcional: a tela permite pular essa etapa.
        scheduling.setImageUrl(imageUrl);
        // Observação é opcional: texto vazio vira nulo.
        scheduling.setObservation(
                observation == null || observation.isBlank() ? null : observation.trim());
        scheduling.setCancellationToken(UUID.randomUUID().toString());
        scheduling.setCanceled(false);

        Scheduling saved = schedulingRepository.save(scheduling);

        // RF11 + RF12: confirmação por e-mail para cliente e profissional, com link de cancelamento.
        schedulingEmailService.sendConfirmation(saved);

        return saved;
    }

    public List<Scheduling> findAll() {
        return schedulingRepository.findAll();
    }

    public Scheduling findById(Long id) {
        return schedulingRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Agendamento não encontrado: " + id));
    }

    public List<Scheduling> findByClient(Long clientId) {
        return schedulingRepository.findByClientId(clientId);
    }

    public List<Scheduling> findByProfessional(Long professionalId) {
        return schedulingRepository.findByProfessionalId(professionalId);
    }

    public List<Scheduling> findActive() {
        return schedulingRepository.findByCanceledFalse();
    }

    @Transactional
    public void cancel(Long id) {
        Scheduling scheduling = findById(id);
        scheduling.setCanceled(true);

        // RF13: alerta de cancelamento por e-mail para cliente e profissional.
        schedulingEmailService.sendCancellationAlert(scheduling);
    }

    @Transactional
    public void cancelByToken(String token) {
        Scheduling scheduling = schedulingRepository.findByCancellationToken(token)
                .orElseThrow(() -> new EntityNotFoundException("Token de cancelamento inválido."));
        if (scheduling.isCanceled()) {
            throw new IllegalStateException("Este agendamento já foi cancelado.");
        }
        if (scheduling.getScheduledAt().isBefore(LocalDateTime.now())) {
            throw new IllegalStateException("Este agendamento já passou e não pode mais ser cancelado.");
        }
        scheduling.setCanceled(true);

        // RF13: alerta de cancelamento por e-mail para cliente e profissional.
        schedulingEmailService.sendCancellationAlert(scheduling);
    }

    @Transactional
    public void delete(Long id) {
        Scheduling scheduling = findById(id);
        schedulingRepository.delete(scheduling);
    }
}