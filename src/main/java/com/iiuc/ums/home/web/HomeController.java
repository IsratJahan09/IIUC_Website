package com.iiuc.ums.home.web;

import com.iiuc.ums.communication.service.CommunicationService;
import com.iiuc.ums.home.content.Notice;
import com.iiuc.ums.home.content.Program.Level;
import com.iiuc.ums.home.service.HomeContentService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class HomeController {

    static final int NOTICES_ON_HOMEPAGE = 5;

    private final HomeContentService content;
    private final CommunicationService communication;

    public HomeController(HomeContentService content, CommunicationService communication) {
        this.content = content;
        this.communication = communication;
    }

    @GetMapping("/")
    public String home(Model model) {
        model.addAttribute("activeNav", "home");
        model.addAttribute("faculties", content.faculties());
        model.addAttribute("undergraduatePrograms", content.programs(Level.UNDERGRADUATE));
        model.addAttribute("postgraduatePrograms", content.programs(Level.POSTGRADUATE));
        // Published notices for the PUBLIC audience, newest first (managed at /admin/notices).
        model.addAttribute("notices", communication.publicNotices().stream()
                .limit(NOTICES_ON_HOMEPAGE)
                .map(n -> new Notice(n.getTitle(), HomeContentService.summarize(n.getBody(), 160), n.getCategory(),
                        n.getCreatedAt().toLocalDate()))
                .toList());
        model.addAttribute("foundedYear", HomeContentService.FOUNDED_YEAR);
        model.addAttribute("campusAcres", HomeContentService.CAMPUS_ACRES);
        model.addAttribute("facultyCount", content.faculties().size());
        model.addAttribute("departmentCount", content.departmentCount());
        model.addAttribute("programCount", content.programCount());
        return "home/index";
    }
}
