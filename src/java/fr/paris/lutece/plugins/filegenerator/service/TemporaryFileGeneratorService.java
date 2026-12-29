/*
 * Copyright (c) 2002-2022, City of Paris
 * All rights reserved.
 *
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions
 * are met:
 *
 *  1. Redistributions of source code must retain the above copyright notice
 *     and the following disclaimer.
 *
 *  2. Redistributions in binary form must reproduce the above copyright notice
 *     and the following disclaimer in the documentation and/or other materials
 *     provided with the distribution.
 *
 *  3. Neither the name of 'Mairie de Paris' nor 'Lutece' nor the names of its
 *     contributors may be used to endorse or promote products derived from
 *     this software without specific prior written permission.
 *
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS"
 * AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE
 * IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE
 * ARE DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT HOLDERS OR CONTRIBUTORS BE
 * LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR
 * CONSEQUENTIAL DAMAGES (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF
 * SUBSTITUTE GOODS OR SERVICES; LOSS OF USE, DATA, OR PROFITS; OR BUSINESS
 * INTERRUPTION) HOWEVER CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER IN
 * CONTRACT, STRICT LIABILITY, OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE)
 * ARISING IN ANY WAY OUT OF THE USE OF THIS SOFTWARE, EVEN IF ADVISED OF THE
 * POSSIBILITY OF SUCH DAMAGE.
 *
 * License 1.0
 */
package fr.paris.lutece.plugins.filegenerator.service;

import fr.paris.lutece.portal.service.util.RepeatedErrorLog;
import java.io.File;
import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import fr.paris.lutece.plugins.filegenerator.business.TemporaryFile;
import fr.paris.lutece.plugins.filegenerator.business.TemporaryFileHome;
import fr.paris.lutece.portal.business.physicalfile.PhysicalFile;
import fr.paris.lutece.portal.business.user.AdminUser;

import fr.paris.lutece.portal.service.i18n.I18nService;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import fr.paris.lutece.portal.service.util.AppPropertiesService;
import fr.paris.lutece.util.file.FileUtil;
import jakarta.enterprise.concurrent.Asynchronous;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.spi.CDI;
import jakarta.inject.Inject;

/**
 * Service tha generates and saves Temporary Files.
 */
@ApplicationScoped
public class TemporaryFileGeneratorService
{
    private static final Logger LOGGER = LogManager.getLogger( );
    private static final Integer FILE_MAX_SIZE = Integer.parseInt( AppPropertiesService.getProperty( "filegenerator.temporaryfiles.max.size", "0" ) );
    private static final String KEY_FILE_TOO_BIG = "filegenerator.temporaryfile.file.too.big";
    private static final Object LOCK = new Object( );

    @Inject
    private TemporaryFileService _temporaryFileService;

    TemporaryFileGeneratorService( )
    {
    }

    /**
     * Returns the unique instance of the {@link TemporaryFileGeneratorService} service.
     * 
     * <p>This method is deprecated and is provided for backward compatibility only. 
     * For new code, use dependency injection with {@code @Inject} to obtain the 
     * {@link TemporaryFileGeneratorService} instance instead.</p>
     * 
     * @return The unique instance of {@link TemporaryFileGeneratorService}.
     * 
     * @deprecated Use {@code @Inject} to obtain the {@link TemporaryFileGeneratorService} 
     * instance. This method will be removed in future versions.
     */
    @Deprecated( since = "3.0", forRemoval = true )
    public static TemporaryFileGeneratorService getInstance( )
    {
    	return CDI.current( ).select( TemporaryFileGeneratorService.class ).get( );
    }

    @Asynchronous
    public void generateFile( IFileGenerator generator, AdminUser user )
    {
        new GenerateFileRunnable( generator, user, _temporaryFileService ).run( );
    }

    static final class GenerateFileRunnable implements Runnable
    {

        private IFileGenerator _generator;
        private AdminUser _user;
        private TemporaryFileService _tempFileService;

        /**
         * Constructor.
         * 
         * @param _generator
         * @param _user
         */
        GenerateFileRunnable( IFileGenerator generator, AdminUser user, TemporaryFileService tempFileService )
        {
            _generator = generator;
            _user = user;
            _tempFileService = tempFileService;
        }

        @Override
        public void run( )
        {
            // This runs in a thread of the managed executor (asynchronous method without result): an exception thrown here would be lost
            // without any log, and the request of the file would stay "in progress" forever
            int idFile;
            try
            {
                idFile = _tempFileService.initTemporaryFile( _user, _generator.getDescription( ) );
            }
            catch( RuntimeException e )
            {
                LOGGER.error( "Error creating the request of a temporary file", e );
                return;
            }
            synchronized( LOCK )
            {
                Path generatedFile = null;
                try
                {
                    generatedFile = _generator.generateFile( );
                }
                catch( IOException | RuntimeException e )
                {
                    // the messages of a generator may quote the data of the file
                    LOGGER.error( "Error generating temporary file with id {}", idFile, RepeatedErrorLog.withoutMessages( e ) );
                }
                try
                {
                    updateTemporaryFile( generatedFile, idFile );
                }
                catch( RuntimeException e )
                {
                    LOGGER.error( "Error storing temporary file with id " + idFile, e );
                    markAsFailed( idFile );
                }
            }
        }

        /**
         * Marks a temporary file as failed (size -1), without throwing
         *
         * @param idFile
         *            the id of the temporary file
         */
        private void markAsFailed( int idFile )
        {
            try
            {
                TemporaryFile file = TemporaryFileHome.findByPrimaryKey( idFile );
                if ( file != null )
                {
                    file.setSize( -1 );
                    TemporaryFileHome.update( file );
                }
            }
            catch( RuntimeException e )
            {
                LOGGER.error( "Error marking as failed the temporary file with id " + idFile, e );
            }
        }

        private void updateTemporaryFile( Path generatedFile, int idFile )
        {
            TemporaryFile file = TemporaryFileHome.findByPrimaryKey( idFile );
            if ( generatedFile != null )
            {
                try
                {
                    PhysicalFile physicalFile = createPhysicalFile( generatedFile );
                    int size = physicalFile.getValue( ).length;
                    file.setSize( size );
                    if ( FILE_MAX_SIZE > 0 && size > FILE_MAX_SIZE )
                    {
                        file.setTitle( I18nService.getLocalizedString( KEY_FILE_TOO_BIG, Locale.getDefault( ) ) );
                        LOGGER.error( "File too big ( " + size + ") : Max size is " + FILE_MAX_SIZE );
                    }
                    else
                    {
                        file.setTitle( _generator.getFileName( ) );
                        file.setMimeType( _generator.getMimeType( ) );
                        file.setDescription( _generator.getDescription( ) );
                        String physicaId = _tempFileService.savePhysicalFile( file, physicalFile );
                        file.setIdPhysicalFile( physicaId );
                        if ( physicaId == null )
                        {
                            // the file store refused the file (error logged by the service): the request failed, it is not a generated file
                            LOGGER.error( "Error storing temporary file with id " + idFile + ": no file stored" );
                            file.setSize( -1 );
                        }
                    }
                }
                catch( IOException e )
                {
                    LOGGER.error( "Error storing temporary file with id " + idFile, e );
                    file.setTitle( "" );
                    file.setSize( -1 );
                }
                finally
                {
                    File [ ] filesToDelete = generatedFile.toFile( ).listFiles( );
                    if ( filesToDelete != null )
                    {
                        for ( File fileToDelete : filesToDelete )
                        {
                            FileUtil.deleteFile( fileToDelete );
                        }
                    }
                    FileUtil.deleteFile( generatedFile.toFile( ) );
                }
            }
            else
            {
                file.setSize( -1 );
            }

            TemporaryFileHome.update( file );
        }

        private PhysicalFile createPhysicalFile( Path generatedFile ) throws IOException
        {
            PhysicalFile physicalFile = new PhysicalFile( );
            if ( _generator.hasMultipleFiles( ) )
            {
                List<Path> files = new ArrayList<>( );
                try ( DirectoryStream<Path> stream = Files.newDirectoryStream( generatedFile ) )
                {
                    for ( Path path : stream )
                    {
                        files.add( path );
                    }
                }
                createZipPhysicalFile( generatedFile, physicalFile, files.toArray( new Path [ files.size( )] ) );
            }
            else
                if ( _generator.isZippable( ) )
                {
                    createZipPhysicalFile( generatedFile, physicalFile, generatedFile );
                }
                else
                {
                    physicalFile.setValue( Files.readAllBytes( generatedFile ) );
                }
            return physicalFile;
        }

        private void createZipPhysicalFile( Path generatedFile, PhysicalFile physicalFile, Path... filesToZip ) throws IOException
        {
            Path zipFile = Paths.get( generatedFile.getParent( ).toString( ), _generator.getFileName( ) );
            try
            {
                FileUtil.zipFiles( zipFile, filesToZip );
                physicalFile.setValue( Files.readAllBytes( zipFile ) );
            }
            finally
            {
                FileUtil.deleteFile( zipFile.toFile( ) );
            }
        }
    }

}
