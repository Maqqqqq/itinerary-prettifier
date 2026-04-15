package itinerary;

import java.io.*;
import java.nio.file.*;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.*;

public class Prettifier {
    private Map<String, String> iataLookup = new HashMap<>();
    private Map<String, String> icaoLookup = new HashMap<>();
    private Map<String, String> iataCityLookup = new HashMap<>();
    private Map<String, String> icaoCityLookup = new HashMap<>();

    public static void main(String[] args) {
        if (args.length == 0) {
            System.out.println("Too few arguments, try:\n'java Prettifier.java ./input.txt ./output.txt ./airport-lookup.csv'");
            return;
        }

        if (args[0].equals("-h")) {
            System.out.println("Itinerary usage:\n'java Prettifier.java ./input.txt ./output.txt ./airport-lookup.csv'");
            return;
        }

        if (args.length == 3) {
            String inputFile = args[0];
            String outputFile = args[1];
            String csvFile = args[2];

            if (!Files.exists(Paths.get(inputFile))) {
                System.out.println("Input not found");
                return;
            }

            if (!Files.exists(Paths.get(csvFile))) {
                System.out.println("Airport lookup not found");
                return;
            }

            Prettifier prettifier = new Prettifier();
            Set<String> requiredIataCodes = new HashSet<>();
            Set<String> requiredIcaoCodes = new HashSet<>();

            try {
                prettifier.extractRequiredCodes(inputFile, requiredIataCodes, requiredIcaoCodes);
                prettifier.loadAirportData(csvFile, requiredIataCodes, requiredIcaoCodes);
                prettifier.processInputFile(inputFile, outputFile);
            } catch (Exception e) {
                System.out.println(e.getMessage());
                return;
            }
        } else {
            System.out.println("Too few arguments\nTry: 'java Prettifier.java ./input.txt ./output.txt ./airport-lookup.csv'");
        }
    }

    private void extractRequiredCodes(String inputFile, Set<String> requiredIataCodes, Set<String> requiredIcaoCodes) throws IOException {
        List<String> inputLines = Files.readAllLines(Paths.get(inputFile));
        for (String line : inputLines) {
            if (line.contains("#")) {
                int iataIndex = line.indexOf('#');
                String iataCode = line.substring(iataIndex + 1, iataIndex + 4).trim();
                if (iataCode.matches("[A-Z]{3}")) {
                    requiredIataCodes.add(iataCode);
                }
            }
            if (line.contains("##")) {
                int icaoIndex = line.indexOf("##");
                String icaoCode = line.substring(icaoIndex + 2, icaoIndex + 6).trim();
                if (icaoCode.matches("[A-Z]{4}")) {
                    requiredIcaoCodes.add(icaoCode);
                }
            }
        }
    }

    private void loadAirportData(String csvFile, Set<String> requiredIataCodes, Set<String> requiredIcaoCodes) throws Exception {
        try (BufferedReader br = new BufferedReader(new FileReader(csvFile))) {
            String headerLine = br.readLine();
            String[] headers = headerLine.split(",");
            
            Map<String, Integer> headerIndexMap = new HashMap<>();
            for (int i = 0; i < headers.length; i++) {
                headerIndexMap.put(headers[i].trim().toLowerCase(), i);
            }
    
            if (!headerIndexMap.containsKey("iata_code") || !headerIndexMap.containsKey("icao_code") || 
                !headerIndexMap.containsKey("name") || !headerIndexMap.containsKey("municipality")) {
                throw new Exception("Airport lookup malformed: Header missing required columns");
            }
    
            int nameIndex = headerIndexMap.get("name");
            int cityIndex = headerIndexMap.get("municipality");
            int icaoIndex = headerIndexMap.get("icao_code");
            int iataIndex = headerIndexMap.get("iata_code");

            String line;
            while ((line = br.readLine()) != null) {
                if (requiredIataCodes.stream().anyMatch(line::contains)) {
                    String[] columns = line.split(",");
                    String airportName = columns[nameIndex].trim();
                    String cityName = columns[cityIndex].trim();
                    String iataCode = columns[iataIndex].trim();
                    if (columns.length < 7) {
                        throw new Exception("Aiport lookup malformed: Missing fields in: " + line);
                    }
                    iataLookup.put(iataCode, airportName);
                    iataCityLookup.put(iataCode, cityName);
                }
                if (requiredIcaoCodes.stream().anyMatch(line::contains)){
                    String[] columns = line.split(",");
                    String airportName = columns[nameIndex].trim();
                    String cityName = columns[cityIndex].trim();
                    String icaoCode = columns[icaoIndex].trim();
                    if (columns.length < 7) {
                        throw new Exception("Aiport lookup malformed: Missing fields in: " + line);
                    }
                    icaoLookup.put(icaoCode, airportName);
                    icaoCityLookup.put(icaoCode, cityName);
                    }
                }
            }
        }

    private void processInputFile(String inputFile, String outputFile) throws IOException {
        List<String> inputLines = Files.readAllLines(Paths.get(inputFile));
        List<String> filteredLines = inputLines.stream()
            .filter(line -> line != null && !line.trim().isEmpty())
            .toList();

        List<String> outputLines = new ArrayList<>();

        for (String line : filteredLines) {
            String processedLine = processLine(line);
            outputLines.add(processedLine);
        }
        Files.write(Paths.get(outputFile), outputLines);
    }

    private String processLine(String line) {
        line = formatString(line);
        line = replaceIATACodes(line);
        line = replaceICAOCodes(line);
        line = processTime(line);
        line = formatString(line);
        return line;
    }

    // Replace IATA or ICAO Code in string, handling city names with *
    private String replaceIATACodes(String line) {
        int iataIndex = line.indexOf('#');
        while (iataIndex != -1) {
            boolean cityRequested = line.charAt(iataIndex - 1) == '*';
            if (iataIndex + 4 <= line.length()) {
                String iataCode = line.substring(iataIndex + 1, iataIndex + 4);
                if (iataCode.matches("[A-Z]{3}")) {
                    String replacement;
                    if (cityRequested) {
                        replacement = iataCityLookup.getOrDefault(iataCode, "*" + "#" + iataCode);
                    } else {
                        replacement = iataLookup.getOrDefault(iataCode, "#" + iataCode);
                    }
                    line = line.substring(0, cityRequested ? iataIndex - 1 : iataIndex) + replacement + line.substring(iataIndex + 4);
                }
            }
            iataIndex = line.indexOf('#', iataIndex + 1);
        }
        return line;
    }

    private String replaceICAOCodes(String line) {
        int icaoIndex = line.indexOf("##");
        while (icaoIndex != -1) {
            boolean cityRequested = line.charAt(icaoIndex - 1) == '*';
            if (icaoIndex + 5 <= line.length()) {
                String icaoCode = line.substring(icaoIndex + 2, icaoIndex + 6);
                if (icaoCode.matches("[A-Z]{4}")) {
                    String replacement;
                    if (cityRequested) {
                        replacement = "\u001B[32m" + icaoCityLookup.getOrDefault(icaoCode, "*" + "##" + icaoCode) + "\u001B[0m";
                    } else {
                        replacement = "\u001B[32m" + icaoLookup.getOrDefault(icaoCode, "##" + icaoCode) + "\u001B[0m";
                    }
                    line = line.substring(0, cityRequested ? icaoIndex - 1 : icaoIndex) + replacement + line.substring(icaoIndex + 6);
                }
            }
            icaoIndex = line.indexOf("##", icaoIndex + 1);
        }
        return line;
    }

    private String processTime(String line) {
        String processedLine = line;

        int dateIndex = processedLine.indexOf("D(");
        while (dateIndex != -1) {
            int endIndex = processedLine.indexOf(")", dateIndex);
            if (endIndex != -1) {
                String dateTimeString = processedLine.substring(dateIndex + 2, endIndex);
                String formattedDate = formatDate(dateTimeString);
                processedLine = processedLine.substring(0, dateIndex) + formattedDate + processedLine.substring(endIndex + 1);
            }
            dateIndex = processedLine.indexOf("D(", dateIndex + 1);
        }

        int time12Index = processedLine.indexOf("T12(");
        while (time12Index != -1) {
            int endIndex = processedLine.indexOf(")", time12Index);
            if (endIndex != -1) {
                String dateTimeString = processedLine.substring(time12Index + 4, endIndex);
                String formattedTime = format12HourTime(dateTimeString);
                processedLine = processedLine.substring(0, time12Index) + formattedTime + processedLine.substring(endIndex + 1);
            }
            time12Index = processedLine.indexOf("T12(", time12Index + 1);
        }

        int time24Index = processedLine.indexOf("T24(");
        while (time24Index != -1) {
            int endIndex = processedLine.indexOf(")", time24Index);
            if (endIndex != -1) {
                String dateTimeString = processedLine.substring(time24Index + 4, endIndex);
                String formattedTime = format24HourTime(dateTimeString);
                processedLine = processedLine.substring(0, time24Index) + formattedTime + processedLine.substring(endIndex + 1);
            }
            time24Index = processedLine.indexOf("T24(", time24Index + 1);
        }

        return processedLine;
    }

    private String formatDate(String time) {
        try {
            OffsetDateTime dateTime = OffsetDateTime.parse(time);
            DateTimeFormatter formatter = DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH);
            return dateTime.format(formatter);
        } catch (DateTimeParseException e) {
            return time;
        }
    }

    private String format12HourTime(String time) {
        try {
            OffsetDateTime dateTime = OffsetDateTime.parse(time);
            DateTimeFormatter formatter = DateTimeFormatter.ofPattern("hh:mma '(UTC'xxx')'", Locale.ENGLISH);
            return dateTime.format(formatter).replace("AM", "AM ").replace("PM", "PM ").trim();
        } catch (DateTimeParseException e) {
            return time;
        }
    }

    private String format24HourTime(String time) {
        try {
            OffsetDateTime dateTime = OffsetDateTime.parse(time);
            DateTimeFormatter formatter = DateTimeFormatter.ofPattern("HH:mm '(UTC'xxx')'", Locale.ENGLISH);
            return dateTime.format(formatter);
        } catch (DateTimeParseException e) {
            return time;
        }
    }

    private String formatString(String line) {
        line = line.replace("\f", "\n")
                   .replace("\r", "\n")
                   .replace("\u000B", "\n");

        line = line.replaceAll("\\s+", " ").trim();
        line = line.substring(0, 1).toUpperCase() + line.substring(1);
        return line;
    }
}
