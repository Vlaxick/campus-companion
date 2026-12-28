package com.campuscompanion.backend;

import com.campuscompanion.backend.controller.DigestController;
import com.campuscompanion.backend.controller.LessonController;
import com.campuscompanion.backend.controller.TaskController;
import com.campuscompanion.backend.repository.PlannerRepository;
import com.campuscompanion.backend.service.LessonService;
import com.campuscompanion.backend.service.DigestService;
import com.campuscompanion.backend.service.TaskService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZoneId;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class PlannerApiTests {
    private final ObjectMapper mapper = JsonMapper.builder().build();

    @Test
    void lessonCrudAndPersistence(@TempDir Path directory) throws Exception {
        var repo = new PlannerRepository(mapper, directory.toString());
        var mvc = mvc(repo);
        String day = LocalDate.now(ZoneId.of("Europe/Kyiv")).plusDays(7).toString();
        var input = """
                {"subject":"Algorithms","teacher":"Test","classRoom":"101",
                "date":"%s","startTime":"12:00","endTime":"13:00"}""".formatted(day);

        String response = mvc.perform(post("/api/lessons").contentType(MediaType.APPLICATION_JSON).content(input))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long id = mapper.readTree(response).get("id").asLong();
        assertTrue(id > 3);
        mvc.perform(get("/api/lessons/by-date").param("date", day))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].subject").value("Algorithms"));
        mvc.perform(put("/api/lessons/{id}", id).contentType(MediaType.APPLICATION_JSON).content(input.replace("101","102")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.classRoom").value("102"));
        var reloaded = new LessonService(new PlannerRepository(mapper,directory.toString()));
        assertEquals("102", reloaded.getLessonsByDate(LocalDate.parse(day)).getFirst().getClassRoom());
        mvc.perform(post("/api/lessons").contentType(MediaType.APPLICATION_JSON).content(input.replace("13:00","11:00")))
                .andExpect(status().isBadRequest());
        mvc.perform(delete("/api/lessons/{id}", id)).andExpect(status().isNoContent());
        mvc.perform(delete("/api/lessons/{id}", id)).andExpect(status().isNotFound());
        mvc.perform(get("/api/lessons/by-date").param("date",day)).andExpect(status().isOk()).andExpect(content().json("[]"));
    }

    @Test
    void tasksAndDigest(@TempDir Path directory) throws Exception {
        var repo = new PlannerRepository(mapper,directory.toString());
        var mvc = mvc(repo);
        String date = LocalDate.now(ZoneId.of("Europe/Kyiv")).toString();
        String input = """
                {"title":"Test homework","subject":"Java","dueDate":"%s","completed":false,"priority":"high"}""".formatted(date);

        var response = mvc.perform(post("/api/tasks").contentType(MediaType.APPLICATION_JSON).content(input))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long id = mapper.readTree(response).get("id").asLong();
        String digest = mvc.perform(get("/api/digest").param("date",date))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertTrue(mapper.readTree(digest).get("text").asString().contains("Test homework"));
        mvc.perform(put("/api/tasks/{id}",id).contentType(MediaType.APPLICATION_JSON).content(input.replace("false","true")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.completed").value(true));
        var reloaded = new TaskService(new PlannerRepository(mapper,directory.toString()));
        assertTrue(reloaded.getAllTasks().stream().anyMatch(t -> t.id() == id && t.completed()));
        digest = mvc.perform(get("/api/digest").param("date",date))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertFalse(mapper.readTree(digest).get("text").asString().contains("Test homework"));
        mvc.perform(post("/api/tasks").contentType(MediaType.APPLICATION_JSON).content(input.replace("Test homework"," ")))
                .andExpect(status().isBadRequest());
        mvc.perform(delete("/api/tasks/{id}",id)).andExpect(status().isNoContent());
    }

    private MockMvc mvc(PlannerRepository repository) {
        var lessons = new LessonService(repository);
        var tasks = new TaskService(repository);
        return MockMvcBuilders.standaloneSetup(
                new LessonController(lessons), new TaskController(tasks), new DigestController(new DigestService(lessons, tasks))).build();
    }
}
