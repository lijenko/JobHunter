package com.jobhunter.profile.application;

import com.jobhunter.matching.application.TechCatalog;
import com.jobhunter.profile.application.ProfileDtos.DetectedSkill;
import com.jobhunter.profile.application.ProfileDtos.ResumeImportResult;
import com.jobhunter.profile.domain.CandidateProfile;
import com.jobhunter.profile.domain.Resume;
import com.jobhunter.profile.infrastructure.ResumeRepository;
import com.jobhunter.shared.audit.AuditService;
import com.jobhunter.shared.util.HashUtil;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.parser.Parser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Importa currículos PDF, DOCX ou TXT: extrai o texto, guarda-o e sugere skills detectadas
 * (com o trecho de evidência). As skills NÃO são adicionadas automaticamente: o usuário confirma.
 */
@Service
public class ResumeImportService {

    static final long MAX_BYTES = 10L * 1024 * 1024;
    static final int MAX_TEXT_CHARS = 200_000;
    private static final long MAX_UNCOMPRESSED_XML = 20L * 1024 * 1024;

    private final ResumeRepository resumes;
    private final CandidateProfileService profileService;
    private final AuditService audit;

    public ResumeImportService(ResumeRepository resumes, CandidateProfileService profileService, AuditService audit) {
        this.resumes = resumes;
        this.profileService = profileService;
        this.audit = audit;
    }

    @Transactional
    public ResumeImportResult importResume(MultipartFile file) throws IOException {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Arquivo vazio");
        }
        if (file.getSize() > MAX_BYTES) {
            throw new IllegalArgumentException("Arquivo maior que 10 MB");
        }
        String fileName = sanitizeFileName(file.getOriginalFilename());
        byte[] bytes = file.getBytes();
        String text = extractText(fileName, bytes);
        if (text.isBlank()) {
            throw new IllegalArgumentException(
                    "Não foi possível extrair texto do arquivo (PDF escaneado/imagem não é suportado)");
        }

        CandidateProfile profile = profileService.getOrCreate();
        Resume resume = resumes.save(new Resume(profile.getId(), fileName, file.getContentType(), file.getSize(),
                text, HashUtil.sha256(text)));

        Set<String> existing = profileService.skillKeys();
        List<DetectedSkill> detected = TechCatalog.detect(text).stream()
                .map(m -> new DetectedSkill(m.technology(), m.evidence(),
                        existing.contains(CandidateProfileService.skillKey(m.technology()))))
                .toList();
        audit.record("RESUME_IMPORTED", "Resume", resume.getId(),
                fileName + " (" + text.length() + " caracteres, " + detected.size() + " tecnologias detectadas)");
        String preview = text.length() > 1500 ? text.substring(0, 1500) + "…" : text;
        return new ResumeImportResult(resume.getId(), fileName, text.length(), preview, detected);
    }

    /** Texto extraído de um currículo do perfil. */
    @Transactional(readOnly = true)
    public Resume get(java.util.UUID id) {
        CandidateProfile profile = profileService.getOrCreate();
        return resumes.findById(id).filter(r -> r.getProfileId().equals(profile.getId()))
                .orElseThrow(() -> new com.jobhunter.shared.exception.ResourceNotFoundException(
                        "Currículo não encontrado: " + id));
    }

    /** Exclui o currículo e o texto extraído (LGPD). As skills já confirmadas permanecem no perfil. */
    @Transactional
    public void delete(java.util.UUID id) {
        Resume resume = get(id);
        resumes.delete(resume);
        audit.record("RESUME_DELETED", "Resume", id, resume.getFileName());
    }

    String extractText(String fileName, byte[] bytes) throws IOException {
        String lower = fileName.toLowerCase(Locale.ROOT);
        String raw;
        if (lower.endsWith(".pdf")) {
            if (!startsWith(bytes, "%PDF")) throw new IllegalArgumentException("Arquivo não é um PDF válido");
            raw = extractPdf(bytes);
        } else if (lower.endsWith(".docx")) {
            if (!startsWith(bytes, "PK")) throw new IllegalArgumentException("Arquivo não é um DOCX válido");
            raw = extractDocx(bytes);
        } else if (lower.endsWith(".txt") || lower.endsWith(".md")) {
            raw = new String(bytes, StandardCharsets.UTF_8);
        } else {
            throw new IllegalArgumentException("Formato não suportado. Use PDF, DOCX ou TXT");
        }
        return clean(raw);
    }

    private static String extractPdf(byte[] bytes) throws IOException {
        try (PDDocument document = Loader.loadPDF(bytes)) {
            if (document.isEncrypted()) {
                throw new IllegalArgumentException("PDF protegido por senha não é suportado");
            }
            return new PDFTextStripper().getText(document);
        }
    }

    /** DOCX = ZIP com word/document.xml. Leitura limitada para evitar zip bombs. */
    static String extractDocx(byte[] bytes) throws IOException {
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(bytes))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (!"word/document.xml".equals(entry.getName())) continue;
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buffer = new byte[8192];
                long total = 0;
                int read;
                while ((read = zip.read(buffer)) > 0) {
                    total += read;
                    if (total > MAX_UNCOMPRESSED_XML) {
                        throw new IllegalArgumentException("DOCX muito grande após descompactação");
                    }
                    out.write(buffer, 0, read);
                }
                Document xml = Jsoup.parse(out.toString(StandardCharsets.UTF_8), "", Parser.xmlParser());
                StringBuilder sb = new StringBuilder();
                for (Element paragraph : xml.select("w|p")) {
                    for (Element t : paragraph.select("w|t, w|tab")) {
                        sb.append(t.tagName().equals("w:tab") ? "\t" : t.text());
                    }
                    sb.append('\n');
                }
                return sb.toString();
            }
        }
        throw new IllegalArgumentException("DOCX inválido: word/document.xml não encontrado");
    }

    static String clean(String raw) {
        String text = raw.replaceAll("[\\p{Cntrl}&&[^\\n\\t]]", " ")
                .replaceAll("[ \\t\\x0B\\f]+", " ")
                .replaceAll("\\n{3,}", "\n\n")
                .trim();
        return text.length() > MAX_TEXT_CHARS ? text.substring(0, MAX_TEXT_CHARS) : text;
    }

    private static boolean startsWith(byte[] bytes, String magic) {
        byte[] m = magic.getBytes(StandardCharsets.US_ASCII);
        if (bytes.length < m.length) return false;
        for (int i = 0; i < m.length; i++) {
            if (bytes[i] != m[i]) return false;
        }
        return true;
    }

    private static String sanitizeFileName(String name) {
        if (name == null || name.isBlank()) return "curriculo";
        String base = name.replace('\\', '/');
        base = base.substring(base.lastIndexOf('/') + 1);
        base = base.replaceAll("[^\\p{L}\\p{N}._ -]", "_");
        return base.length() > 200 ? base.substring(base.length() - 200) : base;
    }
}
