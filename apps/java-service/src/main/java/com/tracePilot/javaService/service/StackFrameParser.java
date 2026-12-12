package com.tracePilot.javaService.service;


import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;


@Service
public class StackFrameParser {

public  static final Pattern FRAME = Pattern.compile("([^/]+):(\\d+):(\\d+)");
  public record Frame(String fileName, int line, int column) {
    }
public Frame parse(String line){
    if(line ==null || line.contains("node_modules")){
    return null;
    }

    Matcher matcher = FRAME.matcher(line);
    Frame found = null;
    while (matcher.find()){
        found =  new Frame(matcher.group(1), Integer.parseInt(matcher.group(2)), Integer.parseInt(matcher.group(3)));
    }
    return found;
}



    public List<Frame> parseAll(String rawStack){

    List<Frame> frames = new ArrayList<>();
    if(rawStack== null || rawStack.isBlank()){
        return frames;
    }

    for(String line :rawStack.split("\\R")){

        Frame frame = parse(line);

        if (frame != null) {
            frames.add(frame);
        }
    }
    return  frames;
    }
}
