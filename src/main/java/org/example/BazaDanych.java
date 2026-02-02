package org.example;

import org.springframework.dao.DataAccessException;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Repository;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.sql.*;
import java.sql.Date;
import java.util.*;
import java.util.stream.Collectors;

@Repository
public class BazaDanych {
    private final JdbcTemplate jdbcTemplate;

    public BazaDanych(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    private List<Choroba> cacheChorob = null;

    private List<Choroba> getChoroby() {
        if (cacheChorob == null) {
            cacheChorob = pobierzWszystkieChoroby();
        }
        return cacheChorob;
    }

    public record PlikDane(byte[] zawartosc, String typ) {}

    private final RowMapper<Zgloszenie> ZGLOSZENIE_MAPPER = (rs, rowNum) -> {
        int id = rs.getInt("zgloszenie_id");
        Pacjent pacjent = PACJENT.mapRow(rs, rowNum);
        List<Objaw> objawy = pobierzObjawyZgloszenia(id);
        List<InfoOPliku> pliki = pobierzSciezkiPlikow(id);

        String ocenaRyzykaZBazy = rs.getString("ocena_ryzyka");

        List<Choroba> wszystkieDefinicje = pobierzWszystkieChoroby();

        Map<Choroba, Float> choroby = new HashMap<>();
        String wynikiTekst = rs.getString("dopasowana_choroba");

        if (wynikiTekst != null && !wynikiTekst.isEmpty()) {
            for (String part : wynikiTekst.split(", ")) {
                try {
                    String nazwaZazyczona = part.split(" \\(")[0].trim();
                    float pkt = 0.0f;
                    if (part.contains("(")) {
                        String pktStr = part.substring(part.indexOf("(") + 1, part.indexOf(" pkt"));
                        pkt = Float.parseFloat(pktStr.replace(",", "."));
                    }

                    final float finalPkt = pkt;
                    wszystkieDefinicje.stream()
                            .filter(c -> c.nazwa().equalsIgnoreCase(nazwaZazyczona))
                            .findFirst()
                            .ifPresentOrElse(
                                    pelna -> choroby.put(pelna, finalPkt),
                                    () -> {
                                        choroby.put(new Choroba(0, nazwaZazyczona, ocenaRyzykaZBazy, 0.0f, 1.0f, new HashMap<>()), finalPkt);
                                    }
                            );
                } catch (Exception e) {
                    System.err.println("Błąd parsowania choroby: " + part);
                }
            }
        }

        return new Zgloszenie(
                id, pacjent, null,
                rs.getTimestamp("data").toLocalDateTime(),
                objawy, choroby,
                ocenaRyzykaZBazy,
                rs.getString("status_zgloszenia"),
                rs.getObject("cisnienie_skurczowe") != null ? rs.getInt("cisnienie_skurczowe") : null,
                rs.getObject("cisnienie_rozkurczowe") != null ? rs.getInt("cisnienie_rozkurczowe") : null,
                rs.getObject("tetno") != null ? rs.getInt("tetno") : null,
                rs.getObject("temperatura") != null ? rs.getDouble("temperatura") : null,
                rs.getObject("saturacja") != null ? rs.getInt("saturacja") : null,
                rs.getObject("glukoza") != null ? rs.getInt("glukoza") : null,
                rs.getString("opis_dodatkowy"),
                pliki,
                rs.getString("odpowiedz_pracownika")
        );
    };


    public List<Choroba> pobierzWszystkieChoroby() {
        String sql = "SELECT c.choroba_id, c.nazwa AS choroba_nazwa, c.poziom_ryzyka, " +
                "c.waga_cci, c.wspolczynnik_jgp, " +
                "o.objaw_id, o.nazwa AS objaw_nazwa, co.waga " +
                "FROM choroba c " +
                "LEFT JOIN choroba_objaw co ON c.choroba_id = co.choroba_id " +
                "LEFT JOIN objawy o ON co.objaw_id = o.objaw_id";

        return jdbcTemplate.query(sql, (ResultSetExtractor<List<Choroba>>) rs -> {
            Map<Integer, Choroba> chorobaMap = new HashMap<>();

            while (rs.next()) {
                int id = rs.getInt("choroba_id");
                Choroba choroba = chorobaMap.get(id);

                if (choroba == null) {
                    choroba = new Choroba(
                            id,
                            rs.getString("choroba_nazwa"),
                            rs.getString("poziom_ryzyka"),
                            rs.getFloat("waga_cci"),
                            rs.getFloat("wspolczynnik_jgp"),
                            new HashMap<>()
                    );
                    chorobaMap.put(id, choroba);
                }

                int objawId = rs.getInt("objaw_id");
                if (objawId > 0) {
                    Objaw objaw = new Objaw(objawId, rs.getString("objaw_nazwa"));
                    choroba.objawyZWagami().put(objaw, rs.getInt("waga"));
                }
            }
            return new ArrayList<>(chorobaMap.values());
        });
    }

    public void zapiszZgloszenie(Zgloszenie zgloszenie, List<MultipartFile> pliki) throws IOException {
        String sqlZgloszenie = "INSERT INTO zgloszenie (pacjent_id, data, ocena_ryzyka, status_zgloszenia, dopasowana_choroba, " +
                "cisnienie_skurczowe, cisnienie_rozkurczowe, tetno, temperatura, saturacja, glukoza) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";

        String wynikiTekst = zgloszenie.dopasowaneChoroby().entrySet().stream()
                .filter(e -> e.getValue() > 0)
                .sorted((e1, e2) -> e2.getValue().compareTo(e1.getValue()))
                .limit(5)
                .map(e -> e.getKey().nazwa() + " (" + String.format("%.1f", e.getValue()) + " pkt)")
                .collect(Collectors.joining(", "));

        KeyHolder keyHolder = new GeneratedKeyHolder();

        jdbcTemplate.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(sqlZgloszenie, new String[] {"zgloszenie_id"});
            ps.setInt(1, zgloszenie.pacjent().pacjentId());
            ps.setTimestamp(2, java.sql.Timestamp.valueOf(zgloszenie.data()));
            ps.setString(3, zgloszenie.ocenaRyzyka());
            ps.setString(4, zgloszenie.statusZgloszenia());
            ps.setString(5, wynikiTekst);
            setOrNull(ps, 6, zgloszenie.cisnienieS());
            setOrNull(ps, 7, zgloszenie.cisnienieR());
            setOrNull(ps, 8, zgloszenie.tetno());
            setOrNull(ps, 9, zgloszenie.temperatura());
            setOrNull(ps, 10, zgloszenie.saturacja());
            setOrNull(ps, 11, zgloszenie.glukoza());
            return ps;
        }, keyHolder);

        Number key = keyHolder.getKey();
        if (key == null) {
            throw new RuntimeException("Nie udało się wygenerować ID dla zgłoszenia.");
        }
        int newId = key.intValue();

        for (Objaw o : zgloszenie.listaObjawow()) {
            jdbcTemplate.update("INSERT INTO zgloszenie_objaw (zgloszenie_id, objaw_id) VALUES (?, ?)", newId, o.objawId());
        }

        if (pliki != null && !pliki.isEmpty()) {
            for (MultipartFile plik : pliki) {
                if (!plik.isEmpty()) {
                    zapiszPlikWBazie(
                            newId,
                            plik.getOriginalFilename(),
                            plik.getContentType(),
                            plik.getBytes()
                    );
                }
            }
        }
    }

    public Optional<PacjentLogowanie> pobierzDaneLogowania(String pesel) {
        String sql = "SELECT pacjent_id, pesel, haslo_hash FROM pacjent WHERE TRIM(pesel) = ? AND aktywny = TRUE";
        try {
            return Optional.ofNullable(jdbcTemplate.queryForObject(sql, (rs, rowNum) -> new PacjentLogowanie(
                    rs.getInt("pacjent_id"), rs.getString("pesel"), rs.getString("haslo_hash")
            ), pesel));
        } catch (EmptyResultDataAccessException e) { return Optional.empty(); }
    }

    public Optional<Pacjent> pobierzPacjenta(Integer pacjentId){
        String sql = "SELECT * FROM pacjent WHERE pacjent_id = ?";
        try { return Optional.ofNullable(jdbcTemplate.queryForObject(sql, PACJENT, pacjentId));
        } catch (EmptyResultDataAccessException e){ return Optional.empty(); }
    }

    public Optional<Pacjent> pobierzPacjentaPoPesel(String pesel) {
        String sql = "SELECT * FROM pacjent WHERE TRIM(pesel) = ?";
        try {
            return Optional.ofNullable(jdbcTemplate.queryForObject(sql, PACJENT, pesel.trim()));
        } catch (EmptyResultDataAccessException e) {
            return Optional.empty();
        }
    }

    public List<Zgloszenie> pobierzWszystkieZgloszenia() {
        String sql = "SELECT z.*, p.* FROM zgloszenie z " +
                "JOIN pacjent p ON z.pacjent_id = p.pacjent_id ORDER BY z.data DESC";
        return jdbcTemplate.query(sql, ZGLOSZENIE_MAPPER);
    }

    public List<Zgloszenie> pobierzAktywneZgloszenia() {
        String sql = "SELECT z.*, p.* FROM zgloszenie z " +
                "JOIN pacjent p ON z.pacjent_id = p.pacjent_id " +
                "WHERE z.status_zgloszenia != 'ZAKONCZONE' " +
                "ORDER BY CASE z.ocena_ryzyka " +
                "  WHEN 'WYSOKIE' THEN 1 " +
                "  WHEN 'SREDNIE' THEN 2 " +
                "  WHEN 'NISKIE' THEN 3 END, z.data ASC";

        return jdbcTemplate.query(sql, ZGLOSZENIE_MAPPER);
    }

    public boolean zaktualizujStatusZgloszenia(int zgloszenieId, String status, String odpowiedz, int pracownikId) {
        String sql = "UPDATE zgloszenie SET status_zgloszenia = ?, odpowiedz_pracownika = ?, pracownik_izby_id = ? WHERE zgloszenie_id = ?";
        try {
            int rows = jdbcTemplate.update(sql, status, odpowiedz, pracownikId, zgloszenieId);
            return rows > 0;
        } catch (Exception e) {
            System.err.println("Błąd SQL: " + e.getMessage());
            return false;
        }
    }

    public List<Zgloszenie> pobierzZgloszeniaPacjenta(int pacjentId) {
        String sql = "SELECT z.*, p.* " +
                "FROM zgloszenie z " +
                "JOIN pacjent p ON z.pacjent_id = p.pacjent_id " +
                "WHERE z.pacjent_id = ? ORDER BY z.data DESC";

        return jdbcTemplate.query(sql, ZGLOSZENIE_MAPPER, pacjentId);
    }

    public Optional<Zgloszenie> pobierzZgloszeniePoId(int zgloszenieId) {
        String sql = "SELECT z.*, p.* FROM zgloszenie z " +
                "JOIN pacjent p ON z.pacjent_id = p.pacjent_id " +
                "WHERE z.zgloszenie_id = ?";
        try {
            return Optional.ofNullable(jdbcTemplate.queryForObject(sql, ZGLOSZENIE_MAPPER, zgloszenieId));
        } catch (EmptyResultDataAccessException e) {
            return Optional.empty();
        }
    }

    public boolean zapiszOdpowiedzPracownika(int zgloszenieId, String odpowiedz, String nowyStatus) {
        String sqlCheck = "SELECT status_zgloszenia FROM zgloszenie WHERE zgloszenie_id = ?";
        try {
            String obecnyStatus = jdbcTemplate.queryForObject(sqlCheck, String.class, zgloszenieId);

            if ("ZAKONCZONE".equals(obecnyStatus) || "ROZPATRZONE".equals(obecnyStatus)) {
                System.out.println("Blokada edycji: Zgłoszenie " + zgloszenieId + " jest już zamknięte.");
                return false;
            }
        } catch (EmptyResultDataAccessException e) {
            return false;
        }

        String sqlUpdate = "UPDATE zgloszenie SET odpowiedz_pracownika = ?, status_zgloszenia = ? WHERE zgloszenie_id = ?";
        return jdbcTemplate.update(sqlUpdate, odpowiedz, nowyStatus, zgloszenieId) > 0;
    }

    private void setOrNull(PreparedStatement ps, int idx, Object val) throws SQLException {
        if (val == null) {
            ps.setNull(idx, Types.NULL);
        } else if (val instanceof Integer) {
            ps.setInt(idx, (Integer) val);
        } else if (val instanceof Float) {
            ps.setFloat(idx, (Float) val);
        } else if (val instanceof Double) {
            ps.setDouble(idx, (Double) val);
        }
    }

    private List<Objaw> pobierzObjawyZgloszenia(int zgloszenieId) {
        return jdbcTemplate.query("SELECT o.* FROM objawy o JOIN zgloszenie_objaw zo ON o.objaw_id = zo.objaw_id WHERE zo.zgloszenie_id = ?",
                (rs, rowNum) -> new Objaw(rs.getInt("objaw_id"), rs.getString("nazwa")), zgloszenieId);
    }

    public List<Objaw> pobierzObjawyPoId(List<Integer> ids) {
        if (ids == null || ids.isEmpty()) return List.of();

        String inSql = String.join(",", Collections.nCopies(ids.size(), "?"));
        return jdbcTemplate.query(
                String.format("SELECT * FROM objawy WHERE objaw_id IN (%s)", inSql),
                (rs, rowNum) -> new Objaw(rs.getInt("objaw_id"), rs.getString("nazwa")),
                ids.toArray()
        );
    }

    public static final RowMapper<Pacjent> PACJENT = (rs, rowNum) -> {
        String chorobyStr = rs.getString("choroby");

        Date data = rs.getDate("data_urodzenia");
        String dataUrodzenia = data != null ? data.toLocalDate().toString() : null;

        return new Pacjent(
                rs.getInt("pacjent_id"),
                rs.getString("imie"),
                rs.getString("nazwisko"),
                rs.getString("pesel"),
                dataUrodzenia,
                rs.getString("plec"),
                rs.getString("email"),
                rs.getString("telefon"),
                (chorobyStr != null && !chorobyStr.isEmpty())
                        ? List.of(chorobyStr.split(";"))
                        : List.of(),
                rs.getString("alergie"),
                rs.getString("leki"),
                rs.getString("haslo_hash"),
                rs.getBoolean("aktywny")
        );
    };

    public boolean zarejestrujPacjenta(Pacjent pacjent) {
        try {
            String sql = "INSERT INTO pacjent(imie, nazwisko, pesel, data_urodzenia, plec, email, telefon, choroby, alergie, leki, haslo_hash, aktywny) " +
                    "VALUES (?, ?, ?, CAST(? AS DATE), ?, ?, ?, ?, ?, ?, ?, TRUE)";

            return jdbcTemplate.update(sql,
                    pacjent.imie(),
                    pacjent.nazwisko(),
                    pacjent.pesel(),
                    pacjent.data_urodzenia(),
                    pacjent.plec(),
                    pacjent.email(),
                    (pacjent.telefon() == null || pacjent.telefon().isBlank() ? null : pacjent.telefon()),
                    (pacjent.choroby() != null ? String.join(";", pacjent.choroby()) : null),
                    (pacjent.alergie() == null || pacjent.alergie().isBlank() ? null : pacjent.alergie()),
                    (pacjent.leki() == null || pacjent.leki().isBlank() ? null : pacjent.leki()),
                    pacjent.hasloHash()
            ) == 1;
        } catch (Exception e) {
            e.printStackTrace();
            return false;
        }
    }

    public boolean edytujDanePacjenta(int pacjentId, String email, String telefon, String alergie, String leki, List<String> choroby) {
        String chorobyStr = (choroby != null && !choroby.isEmpty()) ? String.join(";", choroby) : null;
        String sql = "UPDATE pacjent SET email = ?, telefon = ?, alergie = ?, leki = ?, choroby = ? WHERE pacjent_id = ?";

        try {
            return jdbcTemplate.update(sql, email, telefon, alergie, leki, chorobyStr, pacjentId) > 0;
        } catch (Exception e) {
            e.printStackTrace();
            return false;
        }
    }

    public boolean edytujDanePracownika(int pracownikId, String email, String telefon) {
        String sql = "UPDATE izba SET email = ?, telefon = ? WHERE pracownik_id = ?";
        return jdbcTemplate.update(sql, email, telefon, pracownikId) > 0;
    }

    public List<Objaw> pobierzWszystkieObjawy() {
        String sql = "SELECT * FROM objawy";
        return jdbcTemplate.query(sql, (rs, rowNum) -> new Objaw(
                rs.getInt("objaw_id"),
                rs.getString("nazwa")
        ));
    }

    public boolean peselIstnieje(String pesel){
        String sql = "SELECT COUNT(*) FROM pacjent WHERE pesel = ?";
        Integer count = jdbcTemplate.queryForObject(sql, Integer.class, pesel);
        return count != null && count > 0;
    }

    public Optional<Pracownik> pobierzPracownika(int id) {
        String sql = "SELECT * FROM izba WHERE pracownik_id = ?";
        try {
            return Optional.ofNullable(jdbcTemplate.queryForObject(sql, (rs, rowNum) ->
                    new Pracownik(
                            rs.getInt("pracownik_id"),
                            rs.getString("imie"),
                            rs.getString("nazwisko"),
                            rs.getString("pesel"),
                            rs.getString("email"),
                            rs.getString("telefon"),
                            rs.getString("dzial"),
                            rs.getString("rola"),
                            rs.getString("haslo_hash"),
                            rs.getBoolean("aktywny")

                    ), id));
        } catch (EmptyResultDataAccessException e) {
            return Optional.empty();
        }
    }


    public Optional<PacjentLogowanie> pobierzDaneLogowaniaPracownika(String pesel) {
        String sql = "SELECT pracownik_id, pesel, haslo_hash FROM izba WHERE TRIM(pesel) = ? AND aktywny = TRUE";
        try {
            return Optional.ofNullable(jdbcTemplate.queryForObject(sql, (rs, rowNum) ->
                    new PacjentLogowanie(
                            rs.getInt("pracownik_id"),
                            rs.getString("pesel"),
                            rs.getString("haslo_hash")
                    ), pesel.trim()));
        } catch (EmptyResultDataAccessException e) {
            return Optional.empty();
        }
    }

    public boolean zarejestrujPracownika(Pracownik p) {
        String sql = "INSERT INTO izba (imie, nazwisko, pesel, email, telefon, dzial, rola, haslo_hash, aktywny) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?, ?, TRUE)";
        try {
            return jdbcTemplate.update(sql,
                    p.imie(), p.nazwisko(), p.pesel(), p.email(),
                    p.telefon(), p.dzial(), p.rola(), p.hasloHash()) > 0;
        } catch (Exception e) {
            System.err.println("Błąd SQL przy dodawaniu pracownika: " + e.getMessage());
            return false;
        }
    }

    public List<Pacjent> pobierzWszystkichPacjentow() {
        String sql = "SELECT * FROM pacjent";
        return jdbcTemplate.query(sql, PACJENT);
    }

    public List<Pracownik> pobierzWszystkichPracownikow() {
        String sql = "SELECT pracownik_id, imie, nazwisko, pesel, email, telefon, dzial, rola, aktywny FROM izba ORDER BY nazwisko ASC";

        return jdbcTemplate.query(sql, (rs, rowNum) -> new Pracownik(
                rs.getInt("pracownik_id"),
                rs.getString("imie"),
                rs.getString("nazwisko"),
                rs.getString("pesel"),
                rs.getString("email"),
                rs.getString("telefon"),
                rs.getString("dzial"),
                rs.getString("rola"),
                null,
                rs.getBoolean("aktywny")
        ));
    }
    public boolean adminEdytujPacjenta(int id, String imie, String nazwisko, String pesel, String email) {
        String sql = "UPDATE pacjent SET imie = ?, nazwisko = ?, pesel = ?, email = ? WHERE pacjent_id = ?";
        try {
            return jdbcTemplate.update(sql, imie, nazwisko, pesel, email, id) > 0;
        } catch (DataAccessException e) {
            System.err.println("Błąd podczas edycji pacjenta: " + e.getMessage());
            return false;
        }
    }

    public boolean zmienHasloPoPesel(String tabela, String kolumnaId, String pesel, String stareHasloCzyste, String noweHasloHash, BCryptPasswordEncoder encoder) {
        String sqlId = "SELECT " + kolumnaId + " FROM " + tabela + " WHERE TRIM(pesel) = ?";
        try {
            Integer id = jdbcTemplate.queryForObject(sqlId, Integer.class, pesel.trim());
            if (id != null) {
                return zweryfikujIZmienHaslo(tabela, kolumnaId, id, stareHasloCzyste, noweHasloHash, encoder);
            }
        } catch (EmptyResultDataAccessException e) {
            return false;
        }
        return false;
    }

    public boolean edytujPracownika(int id, String email, String telefon, String dzial, String rola) {
        String sql = "UPDATE izba SET email = ?, telefon = ?, dzial = ?, rola = ? WHERE pracownik_id = ?";
        return jdbcTemplate.update(sql, email, telefon, dzial, rola, id) > 0;
    }

    public boolean zmienStatusPacjenta(int id, boolean status) {
        String sql = "UPDATE pacjent SET aktywny = ? WHERE pacjent_id = ?";
        return jdbcTemplate.update(sql, status, id) > 0;
    }

    public boolean dezaktywujPracownika(int id) {
        String sql = "UPDATE izba SET aktywny = FALSE WHERE pracownik_id = ?";
        return jdbcTemplate.update(sql, id) > 0;
    }

    public boolean aktywujPracownika(int id) {
        String sql = "UPDATE izba SET aktywny = TRUE WHERE pracownik_id = ?";
        return jdbcTemplate.update(sql, id) > 0;
    }

    public String pobierzRolePracownika(int pracownikId) {
        String sql = "SELECT rola FROM izba WHERE pracownik_id = ?";
        try {
            return jdbcTemplate.queryForObject(sql, String.class, pracownikId);
        } catch (EmptyResultDataAccessException e) {
            return null;
        }
    }

    public boolean zweryfikujIZmienHaslo(String tabela, String kolumnaId, int id, String stareHasloCzyste, String noweHasloCzyste, BCryptPasswordEncoder encoder) {
        String sqlPobierz = "SELECT haslo_hash FROM " + tabela + " WHERE " + kolumnaId + " = ?";
        try {
            String aktualnyHash = jdbcTemplate.queryForObject(sqlPobierz, String.class, id);

            System.out.println("Porównuję hasło: " + stareHasloCzyste + " z hashem: " + aktualnyHash);

            if (encoder.matches(stareHasloCzyste, aktualnyHash)) {
                String noweHasloZahashowane = encoder.encode(noweHasloCzyste);
                String sqlUpdate = "UPDATE " + tabela + " SET haslo_hash = ? WHERE " + kolumnaId + " = ?";
                return jdbcTemplate.update(sqlUpdate, noweHasloZahashowane, id) > 0;
            } else {
                System.err.println("BCrypt: Hasła nie pasują!");
                return false;
            }
        } catch (Exception e) {
            System.err.println("Błąd w zweryfikujIZmienHaslo: " + e.getMessage());
            return false;
        }
    }

    public boolean adminResetHaslaSynchronizowany(String pesel, String noweHasloHash) {
        boolean wynikPacjent = false;
        boolean wynikPracownik = false;

        try {
            int updatePacjent = jdbcTemplate.update("UPDATE pacjent SET haslo_hash = ? WHERE pesel = ?", noweHasloHash, pesel);
            wynikPacjent = updatePacjent > 0;
        } catch (Exception e) {
        }

        try {
            int updatePracownik = jdbcTemplate.update("UPDATE izba SET haslo_hash = ? WHERE pesel = ?", noweHasloHash, pesel);
            wynikPracownik = updatePracownik > 0;
        } catch (Exception e) {
        }

        return wynikPacjent || wynikPracownik;
    }

    public boolean zmienHasloSynchronizowane(String pesel, String stareHaslo, String noweHaslo, BCryptPasswordEncoder encoder) {
        boolean sukcesPacjent = false;
        boolean sukcesPracownik = false;

        try {
            Integer pacjentId = jdbcTemplate.queryForObject("SELECT pacjent_id FROM pacjent WHERE pesel = ?", Integer.class, pesel);
            if (pacjentId != null) {
                sukcesPacjent = zweryfikujIZmienHaslo("pacjent", "pacjent_id", pacjentId, stareHaslo, noweHaslo, encoder);
            }
        } catch (Exception e) {
        }

        try {
            Integer pracownikId = jdbcTemplate.queryForObject("SELECT pracownik_id FROM izba WHERE pesel = ?", Integer.class, pesel);
            if (pracownikId != null) {
                sukcesPracownik = zweryfikujIZmienHaslo("izba", "pracownik_id", pracownikId, stareHaslo, noweHaslo, encoder);
            }
        } catch (Exception e) {
        }

        return sukcesPacjent || sukcesPracownik;
    }

    public void zapiszPlikWBazie(int zgloszenieId, String nazwa, String typ, byte[] dane) {
        String sql = "INSERT INTO zgloszenie_pliki (zgloszenie_id, nazwa_pliku, typ_pliku, dane_pliku) VALUES (?, ?, ?, ?)";
        jdbcTemplate.update(sql, zgloszenieId, nazwa, typ, dane);
    }

    public byte[] pobierzBajtyPliku(int plikId) {
        String sql = "SELECT dane_pliku FROM zgloszenie_pliki WHERE plik_id = ?";
        return jdbcTemplate.queryForObject(sql, byte[].class, plikId);
    }

    public Optional<PlikDane> pobierzPlik(int plikId) {
        String sql = "SELECT dane_pliku, typ_pliku FROM zgloszenie_pliki WHERE plik_id = ?";
        try {
            return Optional.ofNullable(jdbcTemplate.queryForObject(sql, (rs, rowNum) ->
                    new PlikDane(rs.getBytes("dane_pliku"), rs.getString("typ_pliku")), plikId));
        } catch (EmptyResultDataAccessException e) {
            return Optional.empty();
        }
    }

    public PlikZBazy pobierzPlikZBazy(Integer idPliku) {
        String sql = "SELECT nazwa_pliku, typ_pliku, dane_pliku FROM zgloszenie_pliki WHERE plik_id = ?";

        return jdbcTemplate.queryForObject(sql, (rs, rowNum) -> new PlikZBazy(
                rs.getString("nazwa_pliku"),
                rs.getString("typ_pliku"),
                rs.getBytes("dane_pliku")
        ), idPliku);
    }

    public record PlikZBazy(String nazwa, String typ, byte[] dane) {}

    private List<InfoOPliku> pobierzSciezkiPlikow(int zgloszenieId) {
        return jdbcTemplate.query(
                "SELECT plik_id, nazwa_pliku, typ_pliku FROM zgloszenie_pliki WHERE zgloszenie_id = ?",
                (rs, rowNum) -> new InfoOPliku(
                        rs.getInt("plik_id"),
                        rs.getString("nazwa_pliku"),
                        rs.getString("typ_pliku")
                ),
                zgloszenieId
        );
    }

    public record InfoOPliku(int plikId, String nazwaPliku, String typPliku) {}

}

