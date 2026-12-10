package ua.edu.ukma.candidai.common.e2e.pages;

import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;
import com.microsoft.playwright.options.FilePayload;

import java.nio.charset.StandardCharsets;

public class ApplyVacancyPage {

    private final Page page;

    public ApplyVacancyPage(Page page) {
        this.page = page;
    }

    public void fillForm(String candidateName, String email, String phone, String fileName) {
        page.getByLabel("Повне ім'я").fill(candidateName);
        page.getByLabel("Електронна пошта").fill(email);
        page.getByLabel("Номер телефону").fill(phone);
        page.locator("#resumeFile").setInputFiles(new FilePayload(
                fileName,
                "application/pdf",
                "%PDF-1.4\n1 0 obj<<>>endobj\ntrailer<<>>\n%%EOF".getBytes(StandardCharsets.UTF_8)
        ));
    }

    public void submit() {
        page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Надіслати заявку")).click();
    }
}
